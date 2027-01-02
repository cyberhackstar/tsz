package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/classes")
@RequiredArgsConstructor
public class RollController {
    private final Access access;
    private final BookingRepo bookings;
    private final GymClassRepo classes;
    private final ClassChangeRepo changes;
    private final UserRepo users;
    private final Clock clock;

    public record Seat(long id,long revision,String name,String outcome) {}
    public record Register(long classId,String name,long branchId,LocalDate date,LocalTime time,
            int capacity,boolean editable,boolean ended,List<Seat> seats) {}
    public record Change(String name,long branchId,LocalDate date,LocalTime time,boolean series,String reason,int affected) {}
    public record Report(List<Register> sessions,List<Change> changes) {}
    private record Key(long id,LocalDate date) {}

    @GetMapping("/history")
    @Transactional(readOnly=true)
    public Report report() {
        var u=access.me();
        var now=LocalDateTime.now(clock);
        var start=now.toLocalDate().minusDays(29);
        boolean owner=u.getRole()==Role.ADMIN;
        boolean member=u.getRole()==Role.MEMBER;
        var rows=bookings.roll(start,now.toLocalDate(),owner,u.getRole()==Role.TRAINER?u.getId():-1L,member?u.getId():-1L);
        var cancelled=member?List.<ClassChange>of():changes.findBySessionDateGreaterThanEqualOrderBySessionDateDesc(start);
        var ids=new HashSet<Long>();
        rows.forEach(b->ids.add(b.getClassId()));
        cancelled.forEach(b->ids.add(b.getClassId()));
        var byId=classes.findAllById(ids).stream().collect(Collectors.toMap(GymClass::getId,c->c));
        var people=member?Map.of(u.getId(),u.getName()):users.findAllById(rows.stream().map(Booking::getMemberId).collect(Collectors.toSet()))
            .stream().collect(Collectors.toMap(User::getId,User::getName));
        var groups=new LinkedHashMap<Key,List<Seat>>();
        for(var row:rows) {
            var c=byId.get(row.getClassId());
            if(row.getDate().atTime(c.getStartTime()).isAfter(now))continue;
            var seats=groups.computeIfAbsent(new Key(c.getId(),row.getDate()),k->new ArrayList<>());
            seats.add(new Seat(row.getId(),row.getRevision(),people.get(row.getMemberId()),row.getOutcome()));
        }
        var sessions=new ArrayList<Register>();
        groups.forEach((k,seats)->{
            var c=byId.get(k.id());
            var starts=k.date().atTime(c.getStartTime());
            sessions.add(new Register(c.getId(),c.getName(),c.getBranchId(),k.date(),c.getStartTime(),c.getCapacity(),
                !member && now.isBefore(starts.plusDays(7)),!now.isBefore(starts.plusHours(1)),seats));
        });
        var log=new ArrayList<Change>();
        for(var item:cancelled) {
            var c=byId.get(item.getClassId());
            if(ClassController.staff(u,c))log.add(new Change(c.getName(),c.getBranchId(),item.getSessionDate(),
                c.getStartTime(),item.isSeries(),item.getReason(),item.getAffected()));
        }
        return new Report(sessions,log);
    }

    public record Mark(@NotNull @PositiveOrZero Long revision,@NotNull @Pattern(regexp="PRESENT|ABSENT|CLEAR") String outcome) {}

    @PutMapping("/attendance/{bookingId}")
    @PreAuthorize("hasAnyRole('ADMIN','TRAINER')")
    @Transactional
    public Seat mark(@PathVariable long bookingId,@Valid @RequestBody Mark mark) {
        var row=bookings.findById(bookingId).filter(b->!b.isWaitlisted()).orElseThrow(Access::notFound);
        var viewer=access.me();
        var c=classes.findById(row.getClassId()).filter(s->ClassController.staff(viewer,s)).orElseThrow(Access::notFound);
        var start=row.getDate().atTime(c.getStartTime());
        var now=LocalDateTime.now(clock);
        if(now.isBefore(start)||!now.isBefore(start.plusDays(7)))throw bad("Use the register within seven days of the start");
        if("ABSENT".equals(mark.outcome()) && now.isBefore(start.plusHours(1)))throw bad("Mark absences when the class ends");
        if(row.getRevision()!=mark.revision())throw bad("The register changed. Refresh before marking attendance.");
        boolean clear="CLEAR".equals(mark.outcome());
        row.setOutcome(clear?null:mark.outcome());
        row.setMarkedBy(clear?null:viewer.getId());
        row.setMarkedAt(clear?null:now);
        bookings.saveAndFlush(row);
        return new Seat(row.getId(),row.getRevision(),users.findById(row.getMemberId()).orElseThrow(Access::notFound).getName(),row.getOutcome());
    }
}

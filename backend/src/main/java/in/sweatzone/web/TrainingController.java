package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/training")
@RequiredArgsConstructor
public class TrainingController {
    private final Alerts alerts;
    private final ClassChangeRepo changes;
    private final UserRepo users;
    private final PaymentRepo payments;
    private final SessionPackRepo packs;
    private final AppointmentRepo appointments;
    private final GymClassRepo classes;
    private final BookingRepo bookings;
    private final Access access;
    private final Clock clock;

    public record Sale(@NotNull UUID requestId,@Min(1) @Max(100) int count,
                       @NotNull LocalDate expiresOn,@Min(1) @Max(10000000) int amount,
                       @NotNull @Pattern(regexp="UPI|Card|Cash") String mode) {}
    public record Open(@NotNull LocalDate date,@Min(0) @Max(23) int hour) {}
    public record Slot(long id,LocalDateTime startsAt,String trainer,String member,long branchId,String state,long revision,boolean started) {}
    public record CalendarView(List<SessionPack> packs,List<Slot> slots) {}

    @GetMapping
    @Transactional(readOnly=true)
    public CalendarView list() {
        var viewer=access.me();
        var now=LocalDateTime.now(clock);
        boolean client=viewer.getRole()==Role.MEMBER;
        var owned=client?packs.findByMemberIdOrderByExpiresOnAscIdAsc(viewer.getId()):List.<SessionPack>of();
        var rows=appointments.findByStartsAtGreaterThanEqualOrderByStartsAt(now.minusDays(30)).stream()
            .filter(a->!"OPEN".equals(a.getState()) || a.getStartsAt().isAfter(now))
            .filter(a->switch(viewer.getRole()) {
                case ADMIN -> true;
                case TRAINER -> viewer.getId()==a.getTrainerId();
                case MEMBER -> viewer.getId().equals(a.getMemberId()) ||
                    (Objects.equals(viewer.getTrainerId(),a.getTrainerId()) && "OPEN".equals(a.getState()));
            }).toList();
        var ids=new HashSet<Long>();
        for(var a:rows) {
            ids.add(a.getTrainerId());
            if(a.getMemberId()!=null) ids.add(a.getMemberId());
        }
        var team=users.findAllById(ids).stream().collect(Collectors.toMap(User::getId,u->u));
        var slots=rows.stream().filter(a->!client || !"OPEN".equals(a.getState()) || team.get(a.getTrainerId()).isActive())
            .map(a->new Slot(a.getId(),a.getStartsAt(),team.get(a.getTrainerId()).getName(),
                a.getMemberId()==null?null:team.get(a.getMemberId()).getName(),a.getBranchId(),a.getState(),a.getRevision(),
                !a.getStartsAt().isAfter(now))).toList();
        return new CalendarView(owned,slots);
    }

    @GetMapping("/packs/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public List<SessionPack> packs(@PathVariable long id) {
        access.member(id);
        return packs.findByMemberIdOrderByExpiresOnAscIdAsc(id);
    }

    @PostMapping("/packs/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public SessionPack sell(@PathVariable long id,@Valid @RequestBody Sale form) {
        var member=users.lockById(id).filter(u->u.getRole()==Role.MEMBER).orElseThrow(Access::notFound);
        var key="pt_"+form.requestId();
        var existing=payments.findByRequestKey(key);
        if(existing.isPresent()) {
            var payment=existing.get();
            var pack=packs.findByPaymentId(payment.getId()).orElseThrow(Access::notFound);
            if(pack.getMemberId()!=id || form.count()!=pack.getTotal() || !form.expiresOn().equals(pack.getExpiresOn())
                || form.amount()!=payment.getAmount() || !form.mode().equals(payment.getMode())) throw bad("Receipt already exists");
            return pack;
        }
        var today=LocalDate.now(clock);
        if(form.expiresOn().isBefore(today) || form.expiresOn().isAfter(today.plusYears(1))) throw bad("Choose an expiry within one year");
        if(!member.canAttend(today)
                || member.getTrainerId()==null || !users.findById(member.getTrainerId()).map(User::isActive).orElse(false))
            throw bad("Assign an active trainer and check membership before selling sessions");
        var p=new Payment();
        p.setTraining(true);
        p.setAmount(form.amount());
        p.setMemberId(id);
        p.setBranchId(member.getBranchId());
        p.setCoachId(member.getTrainerId());
        p.setRequestKey(key);
        p.setMode(form.mode());
        p.setMembershipName("Personal training · "+form.count()+" sessions");
        p.setPaidOn(today);
        p.setValidUntil(form.expiresOn());
        var pack=new SessionPack();
        pack.setMemberId(id);
        pack.setPaymentId(payments.save(p).getId());
        pack.setTotal(form.count());
        pack.setRemaining(form.count());
        pack.setExpiresOn(form.expiresOn());
        return packs.save(pack);
    }

    @PostMapping("/slots")
    @PreAuthorize("hasRole('TRAINER')")
    @Transactional
    public void publish(@Valid @RequestBody Open form) {
        var trainer=users.lockById(access.currentId()).orElseThrow(Access::notFound);
        var start=form.date().atTime(form.hour(),0);
        var now=LocalDateTime.now(clock);
        if(!start.isAfter(now) || start.isAfter(now.plusDays(90))) throw bad("Choose a future hour within 90 days");
        for (var c:classes.findByRetiredFalse()) {
            if (!trainer.getId().equals(c.getTrainerId()) || !overlaps(c.getDayOfWeek(),c.getStartTime(),start)) continue;
            var day=start.toLocalDate();
            if (c.getDayOfWeek()!=start.getDayOfWeek()) day=start.getHour()==0?day.minusDays(1):day.plusDays(1);
            if (!changes.existsByClassIdAndSessionDate(c.getId(),day)) throw bad("This hour overlaps a group class");
        }
        var slot=new Appointment();
        slot.setTrainerId(trainer.getId());
        slot.setBranchId(trainer.getBranchId());
        slot.setStartsAt(start);
        slot.setState("OPEN");
        appointments.save(slot);
    }

    static boolean overlaps(DayOfWeek day,LocalTime time,LocalDateTime slot) {
        // Timetable entries and private sessions occupy one hour, including near midnight.
        int weekly=7*1440;
        int gap=Math.abs((day.getValue()-slot.getDayOfWeek().getValue())*1440+
                time.getHour()*60+time.getMinute()-slot.getHour()*60-slot.getMinute());
        return Math.min(gap,weekly-gap)<60;
    }

    @PutMapping("/slots/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void book(@PathVariable long id) {
        var slot=appointments.lockById(id).orElseThrow(Access::notFound);
        var m=users.lockById(access.currentId()).orElseThrow(Access::notFound);
        if(m.getId().equals(slot.getMemberId()) && "RESERVED".equals(slot.getState()))return;
        if(!Objects.equals(m.getTrainerId(),slot.getTrainerId()) || !users.findById(slot.getTrainerId()).map(User::isActive).orElse(false))
            throw Access.notFound();
        var start=slot.getStartsAt();
        var date=start.toLocalDate();
        if(!start.isAfter(LocalDateTime.now(clock)) || !"OPEN".equals(slot.getState())) throw bad("Hour unavailable");
        if(!m.canAttend(date)) throw bad("Membership paused or inactive on this date");
        var groupIds=bookings.findByDateBetweenOrderByIdAsc(date.minusDays(1),date.plusDays(1)).stream()
            .filter(b->m.getId().equals(b.getMemberId())).map(Booking::getClassId).toList();
        if(classes.findAllById(groupIds).stream().anyMatch(c->overlaps(c.getDayOfWeek(),c.getStartTime(),start)))
            throw bad("This hour overlaps a group booking or waitlist");
        var credit=packs.findByMemberIdAndRemainingGreaterThanAndExpiresOnGreaterThanEqualOrderByExpiresOnAscIdAsc(m.getId(),0,date)
            .stream().findFirst().orElseThrow(()->bad("No session credits valid on that date"));
        credit.setRemaining(credit.getRemaining()-1);
        slot.setPackId(credit.getId());
        slot.setMemberId(m.getId());
        slot.setState("RESERVED");
        alerts.send(slot.getTrainerId(),"Personal session booked",m.getName()+" · "+start.toLocalDate()+" at "+start.toLocalTime()+" IST","training");
    }

    @DeleteMapping("/slots/{id}")
    @Transactional
    public void release(@PathVariable long id,@RequestParam long revision) {
        var slot=appointments.lockById(id).orElseThrow(Access::notFound);
        if(slot.getRevision()!=revision) throw bad("This booking has changed. Refresh the calendar.");
        var viewer=access.me();
        if(viewer.getRole()==Role.TRAINER && viewer.getId()!=slot.getTrainerId()) throw Access.notFound();
        if(viewer.getRole()==Role.MEMBER && (!viewer.getId().equals(slot.getMemberId())
            || !slot.getStartsAt().isAfter(LocalDateTime.now(clock)))) throw Access.notFound();
        if("OPEN".equals(slot.getState())) {
            appointments.delete(slot);
            return;
        }
        if(!"RESERVED".equals(slot.getState()))throw bad("Session is closed");
        users.lockById(slot.getMemberId()).orElseThrow(Access::notFound);
        var pack=packs.findById(slot.getPackId()).orElseThrow(Access::notFound);
        pack.setRemaining(pack.getRemaining()+1);
        boolean client=viewer.getRole()==Role.MEMBER;
        alerts.send(client?slot.getTrainerId():slot.getMemberId(),"Personal session cancelled",
            slot.getStartsAt().toLocalDate()+" at "+slot.getStartsAt().toLocalTime()+" IST. Session credit returned.","training");
        if(viewer.getRole()!=Role.MEMBER) appointments.delete(slot);
        else {
            slot.setState("OPEN");
            slot.setMemberId(null);
            slot.setPackId(null);
        }
    }

    public record Result(@NotNull @Pattern(regexp="COMPLETED|NO_SHOW") String state) {}
    @PostMapping("/slots/{id}/close")
    @PreAuthorize("hasAnyRole('ADMIN','TRAINER')")
    @Transactional
    public void close(@PathVariable long id,@RequestParam long revision,@Valid @RequestBody Result result) {
        var slot=appointments.lockById(id).orElseThrow(Access::notFound);
        if(slot.getRevision()!=revision) throw bad("This booking has changed. Refresh the calendar.");
        var u=access.me();
        if(u.getRole()==Role.TRAINER && u.getId()!=slot.getTrainerId())throw Access.notFound();
        if(!"RESERVED".equals(slot.getState()) || slot.getStartsAt().isAfter(LocalDateTime.now(clock)))
            throw bad("Only started reservations can be closed");
        slot.setState(result.state());
    }
}

package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import static in.sweatzone.web.Reservations.label;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ClassController {
    private final GymClassRepo classes;
    private final AppointmentRepo appointments;
    private final BookingRepo bookings;
    private final UserRepo users;
    private final MembershipRepo plans;
    private final Access access;
    private final Clock clock;
    private final Locations locations;
    private final ClassChangeRepo changes;
    private final Reservations reservations;
    private final Alerts alerts;

    public record ClassForm(@NotBlank @Size(max=80) String name, @NotNull DayOfWeek dayOfWeek,
            @NotNull LocalTime startTime, @Min(1) @Max(200) int capacity, Long trainerId, Long branchId) {}
    public record ClassView(Long id, String name, DayOfWeek dayOfWeek, LocalTime startTime, int capacity,
            Long trainerId, LocalDate date, int booked, boolean mine, List<String> roster,
            int waiting, int waitPosition, String trainer, long branchId) {}
    public record PublicSession(String name, LocalDate date, LocalTime startTime, int remaining, long branchId) {}
    public record Club(List<Membership> plans, List<PublicSession> sessions, List<Branch> branches) {}

    @GetMapping("/public/club")
    @Transactional(readOnly = true)
    public Club club() {
        var active = plans.findAll().stream().filter(Membership::isActive)
            .sorted(Comparator.comparingInt(Membership::getMonths).thenComparingInt(Membership::getPrice)).toList();
        return new Club(active, schedule(null).stream()
            .map(s -> new PublicSession(s.name(), s.date(), s.startTime(), s.capacity() - s.booked(),s.branchId())).toList(), locations.list());
    }

    @GetMapping("/classes")
    @Transactional(readOnly = true)
    public List<ClassView> list() {
        return schedule(access.me());
    }

    private List<ClassView> schedule(User viewer) {
        var now=LocalDateTime.now(clock);
        var all=classes.findByRetiredFalse();
        var skips=changes.findBySessionDateGreaterThanEqualOrderBySessionDateDesc(now.toLocalDate()).stream()
            .collect(Collectors.groupingBy(ClassChange::getClassId,Collectors.mapping(ClassChange::getSessionDate,Collectors.toSet())));
        var dates=all.stream().collect(Collectors.toMap(GymClass::getId,c->next(c,now,skips.getOrDefault(c.getId(),Set.of()))));
        var until=dates.values().stream().max(LocalDate::compareTo).orElse(now.toLocalDate());
        var entries=bookings.findByDateBetweenOrderByIdAsc(now.toLocalDate(),until).stream()
            .filter(b->b.getDate().equals(dates.get(b.getClassId()))).collect(Collectors.groupingBy(Booking::getClassId));
        var ids=new HashSet<Long>();
        for(var c:all){
            if(viewer!=null && c.getTrainerId()!=null)ids.add(c.getTrainerId());
            if(staff(viewer,c))entries.getOrDefault(c.getId(),List.of()).forEach(b->ids.add(b.getMemberId()));
        }
        var people=users.findAllById(ids).stream().collect(Collectors.toMap(User::getId,u->u));
        return all.stream().map(c->{
            int booked=0,waiting=0,position=0;
            boolean mine=false;
            var roster=new ArrayList<String>();
            for(var b:entries.getOrDefault(c.getId(),List.of())) {
                if(b.isWaitlisted())waiting++;
                else {
                    booked++;
                    if(staff(viewer,c))roster.add(people.get(b.getMemberId()).getName());
                }
                if(viewer!=null && viewer.getId().equals(b.getMemberId())) {
                    mine=true;
                    if(b.isWaitlisted())position=waiting;
                }
            }
            var trainer=people.get(c.getTrainerId());
            return new ClassView(c.getId(),c.getName(),c.getDayOfWeek(),c.getStartTime(),c.getCapacity(),
                c.getTrainerId(),dates.get(c.getId()),booked,mine,roster,waiting,position,
                trainer==null || !trainer.isActive()?null:trainer.getName(),c.getBranchId());
        }).sorted(Comparator.comparing(ClassView::date).thenComparing(ClassView::startTime).thenComparing(ClassView::id)).toList();
    }

    static boolean staff(User u,GymClass c) {
        return u!=null && (u.getRole()==Role.ADMIN || u.getRole()==Role.TRAINER && u.getId().equals(c.getTrainerId()));
    }

    @PostMapping("/classes")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public GymClass add(@Valid @RequestBody ClassForm form) {
        var time=form.startTime().withSecond(0).withNano(0);
        if (form.trainerId() != null) {
            users.lockById(form.trainerId()).filter(u -> u.getRole() == Role.TRAINER && u.isActive())
                .orElseThrow(() -> bad("Choose an active trainer"));
            var now=LocalDateTime.now(clock);
            if(classes.findByRetiredFalse().stream().anyMatch(c->form.trainerId().equals(c.getTrainerId())
                && TrainingController.overlaps(form.dayOfWeek(),time,now.with(c.getDayOfWeek()).with(c.getStartTime()))))
                throw bad("This trainer already teaches a class at that time");
            if (appointments.findByTrainerIdAndStartsAtGreaterThanEqual(form.trainerId(),now.minusMinutes(59)).stream()
                .anyMatch(s -> TrainingController.overlaps(form.dayOfWeek(),time,s.getStartsAt())))
                throw bad("Check this trainer’s private session hours first");
        }
        var c = new GymClass();
        c.setName(form.name().trim());
        c.setDayOfWeek(form.dayOfWeek());
        c.setStartTime(time);
        c.setCapacity(form.capacity());
        c.setTrainerId(form.trainerId());
        c.setBranchId(locations.check(form.branchId()));
        return classes.save(c);
    }

    public record Cancellation(@NotNull LocalDate date,@NotBlank @Size(max=160) String reason,boolean series) {}

    @PostMapping("/classes/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void cancelDate(@PathVariable Long id,@Valid @RequestBody Cancellation form) {
        var c=classes.lockById(id).orElseThrow(Access::notFound);
        if(changes.existsByClassIdAndSessionDate(id,form.date()))return;
        requireNext(c,form.date());
        change(c,form.date(),form.reason().strip(),form.series());
    }

    // Retain the original series endpoint for installed clients, preserving past attendance.
    @DeleteMapping("/classes/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void delete(@PathVariable Long id) {
        var c=classes.lockById(id).orElseThrow(Access::notFound);
        if(!c.isRetired())change(c,upcoming(c),"This weekly class has ended.",true);
    }

    private void change(GymClass c,LocalDate date,String reason,boolean series) {
        var rows=bookings.findByClassIdAndDateOrderByIdAsc(c.getId(),date);
        String title=series?"Weekly class retired":"Class cancelled";
        String message=label(c,date)+". "+reason;
        for(var row:rows) alerts.send(row.getMemberId(),title,message,"classes");
        if(c.getTrainerId()!=null)alerts.send(c.getTrainerId(),title,message,"classes");
        bookings.deleteAll(rows);
        var change=new ClassChange();
        change.setClassId(c.getId());
        change.setSessionDate(date);
        change.setAffected(rows.size());
        change.setSeries(series);
        change.setReason(reason);
        change.setChangedBy(access.currentId());
        changes.save(change);
        if(series)c.setRetired(true);
    }

    @PutMapping("/classes/{id}/booking")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void reserve(@PathVariable Long id, @RequestParam LocalDate date, @RequestParam(defaultValue="false") boolean waitlist) {
        var me=users.lockById(access.currentId()).orElseThrow(Access::notFound);
        var c=classes.lockById(id).orElseThrow(Access::notFound);
        requireNext(c,date);
        var start=date.atTime(c.getStartTime());
        if (me.paused(date)) throw bad("Your membership is paused on this date");
        if (!me.canAttend(date)) throw bad("Renew your membership to book this class");
        if (bookings.findByClassIdAndMemberIdAndDate(id, me.getId(), date).isPresent()) return;
        if (!appointments.findByMemberIdAndStartsAtBetween(me.getId(),start.minusMinutes(59),start.plusMinutes(59)).isEmpty())
            throw bad("This class overlaps your personal training booking");
        var other=bookings.findByMemberIdAndDateBetween(me.getId(),date.minusDays(1),date.plusDays(1));
        var times=classes.findAllById(other.stream().map(Booking::getClassId).toList()).stream()
            .collect(Collectors.toMap(GymClass::getId,GymClass::getStartTime));
        if(other.stream().anyMatch(b->Math.abs(Duration.between(start,b.getDate().atTime(times.get(b.getClassId()))).toMinutes())<60))
            throw bad("This time overlaps another class booking or waitlist");
        boolean full=bookings.countByClassIdAndDateAndWaitlistedFalse(id,date)>=c.getCapacity();
        if (!waitlist && full) throw bad("The last spot was just taken. Join the waitlist instead.");
        var booking=new Booking();
        booking.setClassId(id);
        booking.setMemberId(me.getId());
        booking.setDate(date);
        booking.setWaitlisted(full);
        bookings.save(booking);
        alerts.send(me.getId(),full?"You joined the waitlist":"Class booking confirmed",label(c,date),"classes");
    }

    @DeleteMapping("/classes/{id}/booking")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void cancel(@PathVariable Long id, @RequestParam LocalDate date) {
        long member=users.lockById(access.currentId()).orElseThrow(Access::notFound).getId();
        var c=classes.lockById(id).orElseThrow(Access::notFound);
        requireNext(c,date);
        reservations.release(c,member,date);
    }

    private void requireNext(GymClass c,LocalDate date) {
        if(c.isRetired()||!upcoming(c).equals(date))throw bad("That session has changed. Refresh the timetable.");
    }

    private LocalDate upcoming(GymClass c) {
        var now=LocalDateTime.now(clock);
        var skipped=changes.findByClassIdAndSessionDateGreaterThanEqual(c.getId(),now.toLocalDate())
            .stream().map(ClassChange::getSessionDate).collect(Collectors.toSet());
        return next(c,now,skipped);
    }

    private LocalDate next(GymClass c,LocalDateTime now,Set<LocalDate> skipped) {
        var date=now.toLocalDate().with(TemporalAdjusters.nextOrSame(c.getDayOfWeek()));
        if(!date.atTime(c.getStartTime()).isAfter(now)) date=date.plusWeeks(1);
        while(skipped.contains(date))date=date.plusWeeks(1);
        return date;
    }
}

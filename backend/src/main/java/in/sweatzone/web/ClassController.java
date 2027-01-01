package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import static in.sweatzone.security.Access.notFound;

import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.function.Function;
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

    // Positions are derived from the ordered reservations. Removing a booking automatically
    // promotes the first eligible person. No separate waitlist can drift out of sync.
    private List<ClassView> schedule(User viewer) {
        var now = LocalDateTime.now(clock);
        var entries = bookings.findByDateBetweenOrderByIdAsc(now.toLocalDate(), now.toLocalDate().plusWeeks(1));
        var filtered = entries.stream().collect(Collectors.groupingBy(Booking::getClassId));
        var all = classes.findAll();
        var ids = entries.stream().map(Booking::getMemberId).collect(Collectors.toSet());
        all.forEach(c -> { if (c.getTrainerId() != null) ids.add(c.getTrainerId()); });
        var people = users.findAllById(ids).stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return all.stream().map(c -> {
            var date = next(c, now);
            var line = filtered.getOrDefault(c.getId(), List.of()).stream()
                .filter(b -> date.equals(b.getDate())).map(b -> people.get(b.getMemberId()))
                .filter(u -> u != null && u.isActive() && u.getValidUntil() != null && !u.getValidUntil().isBefore(date)).toList();
            int pos = viewer == null ? -1 : line.stream().map(User::getId).toList().indexOf(viewer.getId());
            boolean staff = viewer != null && (viewer.getRole() == Role.ADMIN || viewer.getId().equals(c.getTrainerId()));
            var roster = staff ? line.stream().limit(c.getCapacity()).map(User::getName).toList() : List.<String>of();
            var trainer = people.get(c.getTrainerId());
            return new ClassView(c.getId(), c.getName(), c.getDayOfWeek(), c.getStartTime(), c.getCapacity(),
                c.getTrainerId(), date, Math.min(line.size(), c.getCapacity()), pos >= 0, roster,
                Math.max(line.size() - c.getCapacity(), 0), Math.max(pos + 1 - c.getCapacity(), 0),
                trainer == null || !trainer.isActive() ? null : trainer.getName(), c.getBranchId());
        }).sorted(Comparator.comparing(ClassView::date).thenComparing(ClassView::startTime)).toList();
    }

    @PostMapping("/classes")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public GymClass add(@Valid @RequestBody ClassForm form) {
        if (form.trainerId() != null) {
            users.lockById(form.trainerId()).filter(u -> u.getRole() == Role.TRAINER && u.isActive())
                .orElseThrow(() -> bad("Choose an active trainer"));
            if (appointments.findByTrainerIdAndStartsAtGreaterThanEqual(form.trainerId(),LocalDateTime.now(clock)).stream()
                .anyMatch(s -> TrainingController.overlaps(form.dayOfWeek(),form.startTime(),s.getStartsAt())))
                throw bad("Check this trainer’s private session hours first");
        }
        var c = new GymClass();
        c.setName(form.name().trim());
        c.setDayOfWeek(form.dayOfWeek());
        c.setStartTime(form.startTime().withSecond(0).withNano(0));
        c.setCapacity(form.capacity());
        c.setTrainerId(form.trainerId());
        c.setBranchId(locations.check(form.branchId()));
        return classes.save(c);
    }

    @DeleteMapping("/classes/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void delete(@PathVariable Long id) {
        var c = classes.lockById(id).orElseThrow(() -> notFound());
        bookings.deleteByClassId(id);
        classes.delete(c);
    }

    @PutMapping("/classes/{id}/booking")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void reserve(@PathVariable Long id, @RequestParam LocalDate date, @RequestParam(defaultValue="false") boolean waitlist) {
        var c = session(id, date);
        var me = users.lockById(access.currentId()).orElseThrow(Access::notFound);
        var start = date.atTime(c.getStartTime());
        if (!appointments.findByMemberIdAndStartsAtBetween(me.getId(),start.minusMinutes(59),start.plusMinutes(59)).isEmpty())
            throw bad("This class overlaps your personal training booking");
        if (me.getValidUntil() == null || me.getValidUntil().isBefore(date)) {
            throw bad("Renew your membership to book this class");
        }
        if (bookings.findByClassIdAndMemberIdAndDate(id, me.getId(), date).isPresent()) return;
        if (!waitlist && bookings.eligibleCount(id, date) >= c.getCapacity()) {
            throw bad("The last spot was just taken. Join the waitlist instead.");
        }
        var booking = new Booking();
        booking.setClassId(id);
        booking.setMemberId(me.getId());
        booking.setDate(date);
        bookings.save(booking);
    }

    @DeleteMapping("/classes/{id}/booking")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void cancel(@PathVariable Long id, @RequestParam LocalDate date) {
        session(id, date);
        bookings.findByClassIdAndMemberIdAndDate(id, access.me().getId(), date).ifPresent(bookings::delete);
    }

    private GymClass session(Long id, LocalDate date) {
        var c = classes.lockById(id).orElseThrow(() -> notFound());
        if (!next(c, LocalDateTime.now(clock)).equals(date)) throw bad("That session has changed. Refresh the timetable.");
        return c;
    }

    private LocalDate next(GymClass c, LocalDateTime now) {
        var date = now.toLocalDate().with(TemporalAdjusters.nextOrSame(c.getDayOfWeek()));
        return date.atTime(c.getStartTime()).isAfter(now) ? date : date.plusWeeks(1);
    }
}

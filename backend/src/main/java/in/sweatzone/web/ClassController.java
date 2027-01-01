package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import static in.sweatzone.security.Access.notFound;

import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.temporal.TemporalAdjusters;

@RestController
@RequestMapping("/api/classes")
@RequiredArgsConstructor
public class ClassController {
    private final GymClassRepo classes;
    private final BookingRepo bookings;
    private final UserRepo users;
    private final Access access;
    private final Clock clock;

    public record ClassForm(@NotBlank String name, @NotNull DayOfWeek dayOfWeek, @NotNull LocalTime startTime,
            @Min(1) @Max(200) int capacity, Long trainerId) {}
    public record ClassView(Long id, String name, DayOfWeek dayOfWeek, LocalTime startTime, int capacity,
            Long trainerId, LocalDate date, long booked, boolean mine, List<String> roster) {}

    @GetMapping
    public List<ClassView> list() {
        var me = access.me();
        return classes.findAll().stream().map(c -> {
            var date = next(c);
            var booked = bookings.findByClassIdAndDate(c.getId(), date);
            boolean seesRoster = me.getRole() == Role.ADMIN || me.getId().equals(c.getTrainerId());
            var roster = seesRoster
                ? booked.stream().map(b -> users.findById(b.getMemberId()).map(User::getName).orElse("")).toList()
                : List.<String>of();
            return new ClassView(c.getId(), c.getName(), c.getDayOfWeek(), c.getStartTime(), c.getCapacity(),
                c.getTrainerId(), date, booked.size(),
                booked.stream().anyMatch(b -> b.getMemberId().equals(me.getId())), roster);
        }).sorted(Comparator.comparing(ClassView::date).thenComparing(ClassView::startTime)).toList();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public GymClass add(@Valid @RequestBody ClassForm form) {
        var c = new GymClass();
        c.setName(form.name());
        c.setDayOfWeek(form.dayOfWeek());
        c.setStartTime(form.startTime());
        c.setCapacity(form.capacity());
        c.setTrainerId(form.trainerId());
        return classes.save(c);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void delete(@PathVariable Long id) {
        bookings.deleteByClassId(id);
        classes.deleteById(id);
    }

    /** Books the next session, or cancels it if already booked. */
    @PostMapping("/{id}/booking")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void toggle(@PathVariable Long id) {
        var c = classes.lockById(id).orElseThrow(() -> notFound());
        var me = access.me();
        var date = next(c);
        var existing = bookings.findByClassIdAndMemberIdAndDate(id, me.getId(), date);
        if (existing.isPresent()) {
            bookings.delete(existing.get());
            return;
        }
        if (me.getValidUntil() == null || me.getValidUntil().isBefore(date)) {
            throw bad("Renew your membership to book this class");
        }
        if (bookings.countByClassIdAndDate(id, date) >= c.getCapacity()) {
            throw bad("This class is full");
        }
        var booking = new Booking();
        booking.setClassId(id);
        booking.setMemberId(me.getId());
        booking.setDate(date);
        bookings.save(booking);
    }

    private LocalDate next(GymClass c) {
        var today = LocalDate.now(clock);
        var date = today.with(TemporalAdjusters.nextOrSame(c.getDayOfWeek()));
        return date.equals(today) && !c.getStartTime().isAfter(LocalTime.now(clock)) ? date.plusWeeks(1) : date;
    }
}

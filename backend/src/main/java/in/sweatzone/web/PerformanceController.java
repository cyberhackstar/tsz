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
@RequestMapping("/api/performance")
@RequiredArgsConstructor
public class PerformanceController {
    private final UserRepo users;
    private final PaymentRepo payments;
    private final PayRunRepo runs;
    private final AttendanceRepo attendance;
    private final ProgressRepo progress;
    private final LiftRepo lifts;
    private final AppointmentRepo appointments;
    private final Access access;
    private final Clock clock;

    /** retention is null when no client term ended in the window. */
    public record Card(long id, String name, int clients, int activeClients, int termsEnded, int renewed,
                       Integer retention, long collections, long commissionPaid, int commissionRate,
                       long estimatedCommission, double weeklyVisits, int measured, int towardGoal,
                       int liftingUp, long sessions) {}
    public record Report(LocalDate from, LocalDate to, List<Card> trainers) {}
    public record Rate(@Min(0) @Max(100) int rate) {}

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','TRAINER')")
    @Transactional(readOnly = true)
    public Report report(@RequestParam(defaultValue = "90") int days) {
        if (!List.of(30, 90, 180).contains(days)) throw bad("Choose 30, 90 or 180 days");
        var me = access.me();
        var today = LocalDate.now(clock);
        var from = today.minusDays(days - 1);
        var members = users.findByRoleOrderByName(Role.MEMBER);
        var receipts = payments.findAll().stream()
            .filter(p -> !p.isTraining() && !p.isRefunded() && p.getAmount() > 0 && p.getMemberId() != null)
            .collect(Collectors.groupingBy(Payment::getMemberId));
        var period = payments.findByPaidOnBetween(from, today);
        var visits = attendance.findByDateBetween(from, today).stream()
            .collect(Collectors.groupingBy(Attendance::getMemberId, Collectors.counting()));
        var sessions = appointments.findByStartsAtGreaterThanEqualOrderByStartsAt(from.atStartOfDay()).stream()
            .filter(a -> "COMPLETED".equals(a.getState()))
            .collect(Collectors.groupingBy(Appointment::getTrainerId, Collectors.counting()));

        var cards = new ArrayList<Card>();
        for (var t : users.findByRoleOrderByName(Role.TRAINER)) {
            if (me.getRole() == Role.TRAINER && !me.getId().equals(t.getId())) continue;
            var mine = members.stream().filter(m -> t.getId().equals(m.getTrainerId())).toList();
            var ids = mine.stream().map(User::getId).toList();
            int ended = 0, renewed = 0, active = 0;
            long visited = 0;
            for (var m : mine) {
                if (m.isActive() && m.getValidUntil() != null && !m.getValidUntil().isBefore(today)) {
                    active++;
                    visited += visits.getOrDefault(m.getId(), 0L);
                }
                var history = receipts.getOrDefault(m.getId(), List.of());
                for (var term : history) {
                    var end = term.getValidUntil();
                    if (end == null || end.isBefore(from) || !end.isBefore(today)) continue;
                    ended++;
                    if (history.stream().anyMatch(next -> next.getId() > term.getId())) renewed++;
                }
            }
            var measurements = ids.isEmpty() ? List.<Progress>of() : progress.findByMemberIdInOrderByDateAscIdAsc(ids);
            var logged = ids.isEmpty() ? List.<Lift>of() : lifts.findByMemberIdIn(ids);
            int measured = 0, toward = 0, stronger = 0;
            for (var m : mine) {
                var weights = measurements.stream().filter(p -> m.getId().equals(p.getMemberId())
                    && p.getWeightKg() != null && !p.getDate().isBefore(from)).toList();
                var goal = Objects.toString(m.getGoal(), "").toLowerCase(Locale.ROOT);
                // Only goals with an unambiguous weight direction are counted.
                int direction = goal.contains("lose") ? -1 : goal.contains("gain") || goal.contains("muscle") ? 1 : 0;
                if (direction != 0 && weights.size() >= 2) {
                    measured++;
                    if ((weights.getLast().getWeightKg() - weights.getFirst().getWeightKg()) * direction > 0) toward++;
                }
                var best = new HashMap<String, double[]>();
                for (var l : logged) {
                    if (!m.getId().equals(l.getMemberId())) continue;
                    var b = best.computeIfAbsent(l.getExercise().trim().toLowerCase(Locale.ROOT), k -> new double[] {-1, -1});
                    int slot = l.getDate().isBefore(from) ? 0 : 1;
                    b[slot] = Math.max(b[slot], l.getWeightKg());
                }
                if (best.values().stream().anyMatch(b -> b[0] >= 0 && b[1] > b[0])) stronger++;
            }
            long collections = period.stream().filter(p -> t.getId().equals(p.getCoachId()))
                .mapToLong(Payment::getAmount).sum();
            long paid = runs.findByTrainerIdOrderByPeriodDesc(t.getId()).stream()
                .filter(r -> !r.getRecordedOn().isBefore(from)).mapToLong(PayRun::getCommission).sum();
            cards.add(new Card(t.getId(), t.getName(), mine.size(), active, ended, renewed,
                ended == 0 ? null : Math.round(renewed * 100f / ended), collections, paid, t.getCommissionRate(),
                Math.round(collections * (t.getCommissionRate() / 100.0)),
                active == 0 ? 0 : Math.round(visited * 70.0 / days / active) / 10.0,
                measured, toward, stronger, sessions.getOrDefault(t.getId(), 0L)));
        }
        return new Report(from, today, cards);
    }

    @PutMapping("/{id}/rate")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void rate(@PathVariable long id, @Valid @RequestBody Rate body) {
        users.lockById(id).filter(u -> u.getRole() == Role.TRAINER).orElseThrow(Access::notFound)
            .setCommissionRate(body.rate());
    }
}

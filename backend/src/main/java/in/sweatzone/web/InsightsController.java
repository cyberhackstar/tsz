package in.sweatzone.web;

import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/**
 * Renewal forecast and dropout risk from the club's own records. The score is a fixed set of rules,
 * shown with its reasons, and is not a trained model.
 */
@RestController
@RequestMapping("/api/insights")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class InsightsController {
    private static final int GRACE_DAYS = 14, MIN_SAMPLE = 10;
    private static final double DEFAULT_RATE = 0.7;

    private final UserRepo users;
    private final PaymentRepo payments;
    private final AttendanceRepo attendance;
    private final Clock clock;

    public record Month(String month, long members, long listValue, long expected) {}
    public record Risk(long id, String name, String phone, int score, String level, List<String> reasons,
                       LocalDate validUntil, long value) {}
    public record Report(LocalDate today, int renewalRate, int sample, boolean assumedRate,
                         List<Month> forecast, List<Risk> atRisk) {}

    @GetMapping
    @Transactional(readOnly = true)
    public Report report() {
        var today = LocalDate.now(clock);
        var receipts = payments.findAll().stream()
            .filter(p -> !p.isTraining() && !p.isRefunded() && p.getAmount() > 0 && p.getMemberId() != null)
            .collect(Collectors.groupingBy(Payment::getMemberId));

        // Of the terms that ended in the past year (and had time to be renewed), how many were?
        int sample = 0, renewed = 0;
        for (var history : receipts.values()) {
            for (var term : history) {
                var end = term.getValidUntil();
                if (end == null || end.isAfter(today.minusDays(GRACE_DAYS)) || end.isBefore(today.minusYears(1))) continue;
                sample++;
                if (history.stream().anyMatch(next -> next.getId() > term.getId()
                        && !next.getPaidOn().isAfter(end.plusDays(GRACE_DAYS)))) renewed++;
            }
        }
        boolean assumed = sample < MIN_SAMPLE;
        double rate = assumed ? DEFAULT_RATE : (double) renewed / sample;

        var visits = attendance.findByDateBetween(today.minusDays(55), today).stream()
            .collect(Collectors.groupingBy(Attendance::getMemberId,
                Collectors.mapping(Attendance::getDate, Collectors.toList())));
        var lastSeen = attendance.summary(today).stream()
            .collect(Collectors.toMap(AttendanceRepo.Summary::getMemberId, AttendanceRepo.Summary::getLatest));

        var months = new TreeMap<YearMonth, double[]>();
        for (int i = 0; i < 3; i++) months.put(YearMonth.from(today).plusMonths(i), new double[3]);
        var risks = new ArrayList<Risk>();
        for (var m : users.findByRoleOrderByName(Role.MEMBER)) {
            var end = m.getValidUntil();
            if (!m.isActive() || end == null || m.paused(today) || end.isBefore(today.minusDays(30))) continue;
            var history = receipts.getOrDefault(m.getId(), List.of());
            long value = history.stream().max(Comparator.comparing(Payment::getId)).map(Payment::getAmount).orElse(0);
            var risk = score(m, today, visits.getOrDefault(m.getId(), List.of()), lastSeen.get(m.getId()), value);
            if (risk.score() >= 30) risks.add(risk);
            var bucket = months.get(YearMonth.from(end));
            if (bucket != null && !end.isBefore(today)) {
                double weight = "HIGH".equals(risk.level()) ? 0.6 : "MEDIUM".equals(risk.level()) ? 0.85 : 1;
                bucket[0]++;
                bucket[1] += value;
                bucket[2] += value * rate * weight;
            }
        }
        risks.sort(Comparator.comparingInt(Risk::score).reversed().thenComparing(Risk::name));
        var forecast = months.entrySet().stream().map(e -> new Month(e.getKey().toString(),
            (long) e.getValue()[0], (long) e.getValue()[1], Math.round(e.getValue()[2]))).toList();
        return new Report(today, (int) Math.round(rate * 100), sample, assumed, forecast, risks);
    }

    private Risk score(User m, LocalDate today, List<LocalDate> recent, LocalDate latest, long value) {
        int score = 0;
        var reasons = new ArrayList<String>();
        var since = latest != null ? latest : m.getJoinedOn() != null ? m.getJoinedOn() : today;
        long away = ChronoUnit.DAYS.between(since, today);
        if (away >= 7) {
            score += away >= 21 ? 45 : away >= 14 ? 30 : 15;
            reasons.add(latest == null ? "No visit recorded in " + away + " days" : "Last visit " + away + " days ago");
        }
        long now = recent.stream().filter(d -> d.isAfter(today.minusDays(28))).count();
        long before = recent.size() - now;
        if (before >= 4 && now * 2 <= before) {
            score += 20;
            reasons.add("Visits fell from " + before + " to " + now + " in 4 weeks");
        }
        long left = ChronoUnit.DAYS.between(today, m.getValidUntil());
        if (left < 0) {
            score += 35;
            reasons.add("Expired " + -left + " days ago");
        } else if (left <= 14) {
            score += 15;
            reasons.add("Expires in " + left + " days");
        }
        if (m.getJoinedOn() != null && m.getJoinedOn().isAfter(today.minusDays(45))
                && m.getJoinedOn().isBefore(today.minusDays(13)) && recent.size() < 4) {
            score += 10;
            reasons.add("New member without a routine yet");
        }
        score = Math.min(score, 100);
        var level = score >= 60 ? "HIGH" : score >= 30 ? "MEDIUM" : "LOW";
        return new Risk(m.getId(), m.getName(), m.getPhone(), score, level, reasons, m.getValidUntil(), value);
    }
}

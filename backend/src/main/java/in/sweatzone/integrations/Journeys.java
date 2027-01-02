package in.sweatzone.integrations;

import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.web.Alerts;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Automated in-app messages, also pushed to subscribed devices. Every rule is off until the owner
 * turns it on. A claim row per member, rule and occasion prevents repeats.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class Journeys {
    private static final Map<String, Integer> DEFAULT_DAYS =
        Map.of("BIRTHDAY", 0, "MISSED_WORKOUT", 7, "RENEWAL", 7, "REENGAGE", 14);

    private final JourneyRuleRepo rules;
    private final JourneySentRepo sent;
    private final UserRepo users;
    private final AttendanceRepo attendance;
    private final Alerts alerts;
    private final TransactionTemplate tx;
    private final Clock clock;

    private record Message(String reference, String title, String body, String destination) {}

    public List<JourneyRule> rules() {
        var saved = rules.findAll().stream().collect(Collectors.toMap(JourneyRule::getType, r -> r));
        return List.of("BIRTHDAY", "MISSED_WORKOUT", "RENEWAL", "REENGAGE").stream().map(type -> {
            var rule = saved.get(type);
            if (rule == null) {
                rule = new JourneyRule();
                rule.setType(type);
                rule.setDays(DEFAULT_DAYS.get(type));
            }
            return rule;
        }).toList();
    }

    @Scheduled(cron = "0 15 10-17 * * *", zone = "Asia/Kolkata")
    public void scheduled() {
        run();
    }

    public int run() {
        var enabled = rules().stream().filter(JourneyRule::isEnabled).toList();
        if (enabled.isEmpty()) return 0;
        var today = LocalDate.now(clock);
        var lastSeen = attendance.summary(today).stream()
            .collect(Collectors.toMap(AttendanceRepo.Summary::getMemberId, AttendanceRepo.Summary::getLatest));
        int count = 0;
        for (var member : users.findByRoleOrderByName(Role.MEMBER)) {
            if (!member.isActive()) continue;
            for (var rule : enabled) {
                var message = due(rule, member, today, lastSeen.get(member.getId()));
                if (message != null && send(member.getId(), rule.getType(), message, today)) count++;
            }
        }
        return count;
    }

    private Message due(JourneyRule rule, User m, LocalDate today, LocalDate latest) {
        var end = m.getValidUntil();
        var first = m.getName().split(" ")[0];
        switch (rule.getType()) {
            case "BIRTHDAY" -> {
                var born = m.getBirthDate();
                // withYear moves 29 February to 28 February in other years.
                if (born == null || !born.withYear(today.getYear()).equals(today)) return null;
                return new Message(String.valueOf(today.getYear()), "Happy birthday, " + first,
                    "Everyone at the club wishes you a strong year ahead.", "me/overview");
            }
            case "MISSED_WORKOUT" -> {
                var since = latest != null ? latest : m.getJoinedOn();
                if (since == null || !m.canAttend(today)) return null;
                long away = ChronoUnit.DAYS.between(since, today);
                if (away < rule.getDays()) return null;
                return new Message(since.toString(), "Your next session is waiting",
                    "It has been " + away + " days, " + first + ". A short workout today is a good way back in.", "classes");
            }
            case "RENEWAL" -> {
                if (end == null || end.isBefore(today) || end.isAfter(today.plusDays(rule.getDays()))) return null;
                return new Message(end.toString(), "Membership renewal",
                    "Your membership is valid until " + end + ". Renew to keep your place.", "me/payments");
            }
            case "REENGAGE" -> {
                // A 30-day window, so switching the rule on does not message long-gone accounts.
                if (end == null || end.isAfter(today.minusDays(rule.getDays()))
                        || end.isBefore(today.minusDays(rule.getDays() + 30L))) return null;
                return new Message(end.toString(), "We kept your spot",
                    "Your training history is still here, " + first + ". Talk to the desk about coming back.", "me/payments");
            }
            default -> {
                return null;
            }
        }
    }

    private boolean send(long member, String type, Message message, LocalDate today) {
        try {
            return Boolean.TRUE.equals(tx.execute(status -> {
                if (sent.existsByMemberIdAndTypeAndReference(member, type, message.reference())) return false;
                var claim = new JourneySent();
                claim.setMemberId(member);
                claim.setType(type);
                claim.setReference(message.reference());
                claim.setSentOn(today);
                sent.saveAndFlush(claim);
                alerts.send(member, message.title(), message.body(), message.destination());
                return true;
            }));
        } catch (DataIntegrityViolationException duplicate) {
            log.debug("Journey already claimed for member {}", member);
            return false;
        }
    }
}

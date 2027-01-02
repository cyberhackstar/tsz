package in.sweatzone.web;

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
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CoachingController {
    private final JournalRepo journal;
    private final UserRepo users;
    private final AttendanceRepo attendance;
    private final Access access;
    private final Clock clock;

    public record Message(@NotBlank @Size(max=1000) String message) {}
    public record Client(Long id, String name, LocalDate validUntil, String goal, long visits,
                         LocalDate lastVisit, String trainer) {}

    @GetMapping("/members/{id}/journal")
    public List<JournalEntry> entries(@PathVariable Long id) {
        access.member(id);
        return journal.findTop100ByMemberIdOrderByIdDesc(id);
    }

    @PostMapping("/members/{id}/journal")
    public JournalEntry send(@PathVariable Long id, @RequestBody @Valid Message body) {
        access.member(id);
        var sender = access.me();
        var entry = new JournalEntry();
        entry.setAuthorId(sender.getId());
        entry.setMemberId(id);
        entry.setAuthor(sender.getName());
        entry.setRole(sender.getRole());
        entry.setSentAt(LocalDateTime.now(clock).withNano(0));
        entry.setMessage(body.message().trim());
        return journal.save(entry);
    }

    @GetMapping("/coaching")
    @PreAuthorize("hasAnyRole('ADMIN','TRAINER')")
    public List<Client> clients() {
        var me = access.me();
        var today = LocalDate.now(clock);
        var team = me.getRole() == Role.ADMIN ? users.findByRoleOrderByName(Role.MEMBER)
            : users.findByRoleAndTrainerIdOrderByName(Role.MEMBER, me.getId());
        var names = users.findByRoleOrderByName(Role.TRAINER).stream().filter(User::isActive)
            .collect(Collectors.toMap(User::getId, User::getName));
        var visits = attendance.summary(today.minusDays(6)).stream()
            .collect(Collectors.toMap(AttendanceRepo.Summary::getMemberId, v -> v));
        return team.stream().filter(m->m.isActive() && !m.paused(today) && (m.getValidFrom()==null || !m.getValidFrom().isAfter(today))).map(m -> {
            var v = visits.get(m.getId());
            return new Client(m.getId(), m.getName(), m.getValidUntil(), m.getGoal(),
                v == null ? 0 : v.getVisits(), v == null ? null : v.getLatest(), names.get(m.getTrainerId()));
        }).sorted(Comparator.comparing(Client::lastVisit, Comparator.nullsFirst(Comparator.naturalOrder()))).toList();
    }
}

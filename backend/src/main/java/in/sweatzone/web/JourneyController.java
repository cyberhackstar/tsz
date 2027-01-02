package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.*;
import in.sweatzone.integrations.Journeys;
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

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class JourneyController {
    private final Journeys journeys;
    private final JourneyRuleRepo rules;
    private final JourneySentRepo sent;
    private final UserRepo users;
    private final Access access;
    private final Clock clock;

    public record Sent(long id, String member, String type, LocalDate sentOn) {}
    public record Board(List<JourneyRule> rules, List<Sent> recent) {}
    public record Change(boolean enabled, @Min(0) @Max(90) int days) {}
    public record Birthday(LocalDate birthDate) {}
    public record Ran(int sent) {}

    @GetMapping("/journeys")
    @PreAuthorize("hasRole('ADMIN')")
    public Board board() {
        var names = new HashMap<Long, String>();
        users.findByRoleOrderByName(Role.MEMBER).forEach(u -> names.put(u.getId(), u.getName()));
        return new Board(journeys.rules(), sent.findTop50ByOrderByIdDesc().stream()
            .map(s -> new Sent(s.getId(), names.get(s.getMemberId()), s.getType(), s.getSentOn())).toList());
    }

    @PutMapping("/journeys/{type}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public JourneyRule change(@PathVariable String type, @Valid @RequestBody Change body) {
        var rule = journeys.rules().stream().filter(r -> r.getType().equals(type)).findFirst()
            .orElseThrow(Access::notFound);
        if (!"BIRTHDAY".equals(type) && body.days() < 1) throw bad("Choose at least one day");
        rule.setEnabled(body.enabled());
        rule.setDays(body.days());
        return rules.save(rule);
    }

    @PostMapping("/journeys/run")
    @PreAuthorize("hasRole('ADMIN')")
    public Ran run() {
        return new Ran(journeys.run());
    }

    @GetMapping("/members/{id}/birthday")
    @PreAuthorize("hasAnyRole('ADMIN','MEMBER')")
    public Birthday birthday(@PathVariable long id) {
        return new Birthday(access.member(id).getBirthDate());
    }

    @PutMapping("/members/{id}/birthday")
    @PreAuthorize("hasAnyRole('ADMIN','MEMBER')")
    @Transactional
    public void birthday(@PathVariable long id, @RequestBody Birthday body) {
        access.member(id);
        var today = LocalDate.now(clock);
        var date = body.birthDate();
        if (date != null && (date.isAfter(today.minusYears(5)) || date.isBefore(today.minusYears(110)))) {
            throw bad("Check the date of birth");
        }
        users.lockById(id).orElseThrow(Access::notFound).setBirthDate(date);
    }
}

package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;

import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/gate")
@RequiredArgsConstructor
public class GateController {
    private final GatePassRepo passes;
    private final UserRepo users;
    private final Access access;
    private final ActivityController activity;
    private final Clock clock;

    public record Pass(String code, long seconds) {}
    public record Scan(@NotBlank @Pattern(regexp="[0-9a-f]{32}") String code) {}
    public record Admitted(String name, LocalTime time) {}

    @PostMapping("/pass")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public Pass issue() {
        var m = users.lockById(access.me().getId()).orElseThrow(Access::notFound);
        if (m.getValidUntil() == null || m.getValidUntil().isBefore(LocalDate.now(clock))) {
            throw bad("Renew your membership before requesting a pass");
        }
        var pass = passes.findById(m.getId()).orElseGet(GatePass::new);
        pass.setMemberId(m.getId());
        pass.setCode(UUID.randomUUID().toString().replace("-", ""));
        pass.setExpiresAt(clock.instant().plusSeconds(90));
        pass.setTokenVersion(m.getTokenVersion());
        passes.save(pass);
        return new Pass(pass.getCode(), 90);
    }

    @PostMapping("/scan")
    @PreAuthorize("hasAnyRole('ADMIN','TRAINER')")
    @Transactional
    public Admitted scan(@Valid @RequestBody Scan body) {
        var memberId = passes.memberForCode(body.code()).orElseThrow(() -> bad("Pass invalid or already used"));
        // Lock the same row as pass issuance, then re-read the pass to prevent concurrent reuse.
        var member = users.lockById(memberId).orElseThrow(Access::notFound);
        var pass = passes.findByCode(body.code()).orElseThrow(() -> bad("Pass was replaced"));
        if (!pass.getExpiresAt().isAfter(clock.instant()) || member.getTokenVersion() != pass.getTokenVersion()) {
            throw bad("Pass expired. Ask the member for a fresh pass.");
        }
        var visit = activity.checkIn(memberId);
        passes.delete(pass);
        return new Admitted(member.getName(), visit.getTime());
    }
}

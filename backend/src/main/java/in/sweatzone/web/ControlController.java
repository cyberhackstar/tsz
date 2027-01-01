package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.*;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ControlController {
    private final UserRepo users;
    private final BranchRepo branches;
    private final AuditEventRepo events;
    private final AttendanceRepo attendance;
    private final Access access;
    private final Clock clock;

    public record Actor(long id,String name,Role role) {}
    public record Audit(List<AuditEvent> events,List<Actor> actors,List<Long> paired) {}
    @GetMapping("/control")
    @PreAuthorize("hasRole('ADMIN')")
    public Audit log(@RequestParam(required=false) Long actor) {
        var logs=actor==null? events.findTop100ByOrderByIdDesc():events.findTop100ByActorIdOrderByIdDesc(actor);
        var accounts=users.findAll().stream().map(u->new Actor(u.getId(),u.getName(),u.getRole()))
            .sorted(Comparator.comparing(Actor::name)).toList();
        return new Audit(logs,accounts,branches.findAll().stream().filter(b->b.getDeviceHash()!=null).map(Branch::getId).toList());
    }

    @PostMapping("/control/sessions/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void endSessions(@PathVariable long id) {
        var account=users.lockById(id).filter(u->u.getRole()!=Role.ADMIN).orElseThrow(Access::notFound);
        account.setTokenVersion(account.getTokenVersion()+1);
    }

    public record Key(String value) {}
    private String digest(String key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch(NoSuchAlgorithmException impossible) {throw new IllegalStateException(impossible);}
    }

    @PostMapping("/control/terminals/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Key pair(@PathVariable long id) {
        var branch=branches.lockById(id).orElseThrow(Access::notFound);
        byte[] bytes=new byte[32];
        new SecureRandom().nextBytes(bytes);
        var key=HexFormat.of().formatHex(bytes);
        branch.setDeviceHash(digest(key));
        return new Key(key);
    }

    @DeleteMapping("/control/terminals/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void unpair(@PathVariable long id) {
        branches.lockById(id).orElseThrow(Access::notFound).setDeviceHash(null);
    }

    @PostMapping("/control/badges/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Key badge(@PathVariable long id) {
        var user=users.lockById(id).filter(m->m.getRole()==Role.MEMBER && m.isActive()).orElseThrow(Access::notFound);
        user.setBadge(UUID.randomUUID().toString());
        return new Key(user.getBadge());
    }

    @DeleteMapping("/control/badges/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void unlink(@PathVariable long id) {
        users.lockById(id).orElseThrow(Access::notFound).setBadge(null);
    }

    public record Match(@NotNull UUID badge) {}
    public record Admission(boolean admitted,LocalDate date) {}
    // An on-site gateway supplies its match only. Never upload a face, fingerprint or template.
    @PostMapping("/public/terminal/check-in")
    @Transactional
    public Admission match(@RequestHeader(value="X-TSZ-Terminal",defaultValue="") String key,@Valid @RequestBody Match match) {
        if (key.length()!=64) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Pair this terminal");
        var branch=branches.findByDeviceHash(digest(key)).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Pair this terminal"));
        var now=LocalDateTime.now(clock);
        var today=now.toLocalDate();
        var user=users.findByBadge(match.badge().toString()).filter(m->m.getBranchId()==branch.getId() && m.isActive() &&
            m.getRole()==Role.MEMBER && m.getValidUntil()!=null && !m.getValidUntil().isBefore(today))
            .orElseThrow(()->bad("Admission denied"));
        if(attendance.existsByMemberIdAndDate(user.getId(),today)) throw bad("Already checked in today");
        var visit = new Attendance();
        visit.setMemberId(user.getId());
        visit.setTime(now.toLocalTime().withNano(0));
        visit.setDate(today);
        visit.setBranchId(branch.getId());
        attendance.save(visit);
        return new Admission(true,today);
    }
}

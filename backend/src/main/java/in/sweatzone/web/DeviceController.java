package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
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

/**
 * Fingerprint and face readers match people on the device. They send only their own user number here.
 * No biometric image or template is accepted or stored.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DeviceController {
    private final AccessDeviceRepo devices;
    private final DeviceEnrolmentRepo enrolments;
    private final DeviceEventRepo events;
    private final UserRepo users;
    private final AttendanceRepo attendance;
    private final Locations locations;
    private final Access access;
    private final Clock clock;

    public record NewDevice(@NotBlank @Size(max = 60) String name,
                            @NotNull @Pattern(regexp = "FINGERPRINT|FACE") String kind, @NotNull Long branchId) {}
    public record Paired(long id, String key) {}
    public record Enrol(@NotNull Long memberId,
                        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,64}") String externalId,
                        @AssertTrue(message = "Record the member's consent first") boolean consent) {}
    public record DeviceView(long id, long branchId, String name, String kind, boolean paired, LocalDateTime lastSeen) {}
    public record Link(long id, long deviceId, long memberId, String member, String externalId, LocalDate consentedOn) {}
    public record Entry(long id, long deviceId, String member, boolean admitted, LocalDateTime at) {}
    public record Board(List<DeviceView> devices, List<Link> enrolments, List<Entry> events) {}

    @GetMapping("/devices")
    @PreAuthorize("hasRole('ADMIN')")
    public Board board() {
        var names = new HashMap<Long, String>();
        users.findByRoleOrderByName(Role.MEMBER).forEach(u -> names.put(u.getId(), u.getName()));
        return new Board(
            devices.findAllByOrderByIdAsc().stream().map(d -> new DeviceView(d.getId(), d.getBranchId(), d.getName(),
                d.getKind(), d.getKeyHash() != null, d.getLastSeen())).toList(),
            enrolments.findAllByOrderByIdDesc().stream().map(e -> new Link(e.getId(), e.getDeviceId(), e.getMemberId(),
                names.get(e.getMemberId()), e.getExternalId(), e.getConsentedOn())).toList(),
            events.findTop50ByOrderByIdDesc().stream().map(e -> new Entry(e.getId(), e.getDeviceId(),
                e.getMemberId() == null ? null : names.get(e.getMemberId()), e.isAdmitted(), e.getHappenedAt())).toList());
    }

    @PostMapping("/devices")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Paired add(@Valid @RequestBody NewDevice body) {
        var device = new AccessDevice();
        device.setName(body.name().trim());
        device.setKind(body.kind());
        device.setBranchId(locations.check(body.branchId()));
        var key = newKey();
        device.setKeyHash(digest(key));
        return new Paired(devices.save(device).getId(), key);
    }

    /** Revokes the key and forgets every link. Entry history stays. */
    @DeleteMapping("/devices/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void revoke(@PathVariable long id) {
        devices.findById(id).orElseThrow(Access::notFound).setKeyHash(null);
        enrolments.deleteByDeviceId(id);
    }

    @PostMapping("/devices/{id}/enrolments")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void enrol(@PathVariable long id, @Valid @RequestBody Enrol body) {
        devices.findById(id).filter(d -> d.getKeyHash() != null).orElseThrow(Access::notFound);
        users.findById(body.memberId()).filter(u -> u.getRole() == Role.MEMBER && u.isActive())
            .orElseThrow(Access::notFound);
        if (enrolments.existsByDeviceIdAndExternalId(id, body.externalId())) throw bad("That device user number is taken");
        if (enrolments.existsByDeviceIdAndMemberId(id, body.memberId())) throw bad("This member is already linked");
        var link = new DeviceEnrolment();
        link.setDeviceId(id);
        link.setMemberId(body.memberId());
        link.setExternalId(body.externalId());
        link.setConsentedOn(LocalDate.now(clock));
        link.setRecordedBy(access.currentId());
        enrolments.save(link);
    }

    @DeleteMapping("/devices/enrolments/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void unlink(@PathVariable long id) {
        enrolments.delete(enrolments.findById(id).orElseThrow(Access::notFound));
    }

    public record Match(@NotBlank @Pattern(regexp = "[A-Za-z0-9_:-]{1,64}") String eventId,
                        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,64}") String userId) {}
    public record Admission(boolean admitted) {}

    /** Called by the reader or its on-site adapter after a local match. Open the door only on admitted=true. */
    @PostMapping("/public/devices/events")
    @Transactional
    public Admission event(@RequestHeader(value = "X-TSZ-Device", defaultValue = "") String key,
                           @Valid @RequestBody Match match) {
        if (key.length() != 64) throw unpaired();
        // The device row lock serialises retries of one event.
        var device = devices.lockByKeyHash(digest(key)).orElseThrow(DeviceController::unpaired);
        var now = LocalDateTime.now(clock);
        device.setLastSeen(now);
        var seen = events.findByDeviceIdAndEventId(device.getId(), match.eventId());
        if (seen.isPresent()) {
            // A network retry gets the same answer. An old event replayed later never opens the door.
            return new Admission(seen.get().isAdmitted() && seen.get().getHappenedAt().isAfter(now.minusMinutes(2)));
        }
        var link = enrolments.findByDeviceIdAndExternalId(device.getId(), match.userId());
        var member = link.flatMap(l -> users.lockById(l.getMemberId()));
        var today = now.toLocalDate();
        boolean admitted = member.filter(m -> m.getRole() == Role.MEMBER && m.getBranchId() == device.getBranchId()
            && m.canAttend(today)).isPresent();
        if (admitted && !attendance.existsByMemberIdAndDate(member.get().getId(), today)) {
            var visit = new Attendance();
            visit.setMemberId(member.get().getId());
            visit.setBranchId(device.getBranchId());
            visit.setDate(today);
            visit.setTime(now.toLocalTime().withNano(0));
            attendance.save(visit);
        }
        var event = new DeviceEvent();
        event.setDeviceId(device.getId());
        event.setEventId(match.eventId());
        event.setMemberId(member.map(User::getId).orElse(null));
        event.setAdmitted(admitted);
        event.setHappenedAt(now);
        events.save(event);
        return new Admission(admitted);
    }

    private static ResponseStatusException unpaired() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Pair this device");
    }

    private static String newKey() {
        var bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static String digest(String key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}

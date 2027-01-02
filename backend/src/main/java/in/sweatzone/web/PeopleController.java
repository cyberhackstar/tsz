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

import java.security.SecureRandom;
import org.springframework.security.crypto.password.PasswordEncoder;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PeopleController {
    private final StarterPlans starter;
    private final in.sweatzone.billing.MembershipHistory history;
    private final Reservations reservations;
    private static final String TEMP_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";

    private final UserRepo users;
    private final PasswordEncoder passwords;
    private final Access access;
    private final Clock clock;
    private final Locations locations;
    private final SecureRandom random = new SecureRandom();

    public record Person(@NotBlank @Size(max=80) String name, @NotBlank @Pattern(regexp = "[6-9][0-9]{9}", message = "Enter a 10-digit mobile number") String phone,
            Long trainerId, @Size(max=100) String goal, @Min(50) @Max(250) Integer heightCm, Boolean active, Long branchId, @Valid Intake intake) {}
    public record Created(UserView user, String temporaryPassword) {}

    @GetMapping("/members")
    @PreAuthorize("hasAnyRole('ADMIN','TRAINER')")
    public List<UserView> members() {
        var me = access.me();
        var list = me.getRole() == Role.ADMIN
            ? users.findByRoleOrderByName(Role.MEMBER)
            : users.findByRoleAndTrainerIdOrderByName(Role.MEMBER, me.getId());
        return list.stream().map(u->UserView.of(u,me.getRole()==Role.ADMIN)).toList();
    }

    @GetMapping("/members/{id}")
    public UserView member(@PathVariable Long id) {
        return UserView.of(access.member(id),access.me().getRole()!=Role.TRAINER);
    }

    @PutMapping("/members/{id}/intake")
    @PreAuthorize("hasAnyRole('ADMIN','MEMBER')")
    @Transactional
    public UserView intake(@PathVariable Long id, @Valid @RequestBody Intake form) {
        var me=access.me();
        if(me.getRole()==Role.MEMBER && !me.getId().equals(id)) throw notFound();
        var member=users.lockById(id).filter(u->u.getRole()==Role.MEMBER).orElseThrow(Access::notFound);
        starter.apply(member,form,me.getId());
        return UserView.of(member);
    }

    @GetMapping("/trainers")
    public List<Map<String, Object>> trainers() {
        boolean admin = access.me().getRole() == Role.ADMIN;
        return users.findByRoleOrderByName(Role.TRAINER).stream()
            .map(t -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", t.getId());
                m.put("name", t.getName());
                m.put("active", t.isActive());
                m.put("branchId",t.getBranchId());
                if (admin) {
                    m.put("phone", t.getPhone());
                    m.put("editDates",t.isEditDates());
                    m.put("takePayments",t.isTakePayments());
                    m.put("accessRevision",t.getAccessRevision());
                    m.put("members", users.findByRoleAndTrainerIdOrderByName(Role.MEMBER, t.getId()).size());
                }
                return m;
            }).toList();
    }

    @PostMapping("/members")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Created addMember(@Valid @RequestBody Person body) {
        return create(body, Role.MEMBER);
    }

    @PostMapping("/trainers")
    @PreAuthorize("hasRole('ADMIN')")
    public Created addTrainer(@Valid @RequestBody Person body) {
        return create(body, Role.TRAINER);
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public UserView update(@PathVariable Long id, @Valid @RequestBody Person body) {
        var user = editable(id);
        users.findByPhone(body.phone()).filter(other -> !other.getId().equals(id)).ifPresent(other -> {
            throw bad("That mobile number is already in use");
        });
        if (!user.getPhone().equals(body.phone()) || Boolean.FALSE.equals(body.active())) {
            user.setTokenVersion(user.getTokenVersion() + 1);
            user.setInviteCode(null);
        }
        if (!user.getPhone().equals(body.phone())) {
            user.setReminders(false);
            user.setSmsOptIn(false);
        }
        if(user.getRole()==Role.TRAINER && Boolean.FALSE.equals(body.active()) && user.isActive()) {
            user.setAccessRevision(user.getAccessRevision()+1);
            if(user.isEditDates() || user.isTakePayments()) {
                user.setEditDates(false);
                user.setTakePayments(false);
                history.record(user,"Trainer permissions","Trainer blocked. All membership access removed.",null,null,null);
            }
        }
        apply(user, body);
        if (body.active() != null) {
            if (!body.active() && user.getRole()==Role.MEMBER) reservations.releaseUpcoming(user.getId());
            user.setActive(body.active());
        }
        return UserView.of(users.save(user));
    }

    @PostMapping("/users/{id}/reset-password")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Created reset(@PathVariable Long id) {
        var user = editable(id);
        var temp = temporary(user);
        user.setTokenVersion(user.getTokenVersion() + 1);
        return new Created(UserView.of(users.save(user)), temp);
    }

    private User editable(Long id) {
        return users.lockById(id).filter(u -> u.getRole() != Role.ADMIN).orElseThrow(() -> notFound());
    }

    private Created create(Person body, Role role) {
        if (users.findByPhone(body.phone()).isPresent()) {
            throw bad("That mobile number is already in use");
        }
        var user = new User();
        user.setRole(role);
        user.setJoinedOn(LocalDate.now(clock));
        apply(user, body);
        var temp = temporary(user);
        users.save(user);
        if(role==Role.MEMBER) starter.apply(user,body.intake(),access.currentId());
        return new Created(UserView.of(user), temp);
    }

    private void apply(User user, Person body) {
        if (body.trainerId() != null) {
            users.findById(body.trainerId()).filter(t -> t.getRole() == Role.TRAINER && (t.isActive() || t.getId().equals(user.getTrainerId())))
                .orElseThrow(() -> bad("Unknown trainer"));
        }
        if (body.branchId() != null) user.setBranchId(locations.check(body.branchId()));
        user.setName(body.name().trim());
        user.setPhone(body.phone());
        user.setGoal(body.goal());
        user.setHeightCm(body.heightCm());
        user.setTrainerId(user.getRole() == Role.MEMBER ? body.trainerId() : null);
    }

    private String temporary(User user) {
        var temp = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            temp.append(TEMP_ALPHABET.charAt(random.nextInt(TEMP_ALPHABET.length())));
        }
        user.setPasswordHash(passwords.encode(temp));
        user.setMustChangePassword(true);
        return temp.toString();
    }
}

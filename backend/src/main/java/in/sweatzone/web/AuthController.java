package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import static in.sweatzone.security.Access.notFound;

import in.sweatzone.domain.*;
import in.sweatzone.integrations.Messenger;
import in.sweatzone.security.OtpCodes;
import java.util.concurrent.*;
import lombok.extern.slf4j.Slf4j;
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

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
public class AuthController {
    private final UserRepo users;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;
    private final Access access;
    private final Messenger messenger;
    private final OtpCodes codes;
    // Codes are sent off the request thread, so response time does not reveal who has an account.
    private final ExecutorService outbox = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(100), new ThreadPoolExecutor.DiscardPolicy());
    private final Map<String, Attempts> failures = new ConcurrentHashMap<>();

    private record Attempts(int count, Instant since) {}
    public record Login(@NotBlank @Pattern(regexp="[6-9][0-9]{9}") String phone, @NotBlank @Size(max = 72) String password) {}
    public record NewPassword(@NotBlank String current, @NotBlank @Size(min = 8, max = 72) String password) {}
    public record CodeRequest(@NotBlank @Pattern(regexp="[6-9][0-9]{9}") String phone) {}
    public record CodeLogin(@NotBlank @Pattern(regexp="[6-9][0-9]{9}") String phone,
            @NotBlank @Pattern(regexp="[0-9]{6}") String code) {}
    public record Session(String token, UserView user) {}

    @PostMapping("/auth/login")
    public Session login(@Valid @RequestBody Login body, HttpServletRequest request) {
        if (failures.size() >= 10000) {
            failures.entrySet().removeIf(e -> e.getValue().since().isBefore(Instant.now().minusSeconds(900)));
        }
        var key = body.phone() + "|" + request.getRemoteAddr();
        var seen = failures.get(key);
        if (seen != null && seen.count() >= 5 && seen.since().isAfter(Instant.now().minusSeconds(900))) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again in 15 minutes.");
        }
        var user = users.findByPhone(body.phone())
            .filter(u -> u.isActive() && passwords.matches(body.password(), u.getPasswordHash()))
            .orElse(null);
        if (user == null) {
            if (failures.size() < 10000 || failures.containsKey(key)) failures.merge(key, new Attempts(1, Instant.now()), (old, fresh) ->
                old.since().isBefore(Instant.now().minusSeconds(900)) ? fresh : new Attempts(old.count() + 1, old.since()));
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong mobile number or password");
        }
        failures.remove(key);
        return session(user);
    }

    @GetMapping("/auth/otp")
    public Map<String, Boolean> otpAvailable() {
        return Map.of("enabled", messenger.otpEnabled());
    }

    /** Answers the same way whether or not the number may sign in with a code. */
    @PostMapping("/auth/otp/request")
    public void requestCode(@Valid @RequestBody CodeRequest body) {
        requireOtp();
        if (codeUser(body.phone()).isEmpty()) return;
        codes.issue(body.phone()).ifPresent(code -> outbox.execute(() -> {
            try {
                if (!messenger.sendOtp(body.phone(), code)) log.warn("The provider did not accept a sign-in code");
            } catch (RuntimeException error) {
                log.warn("Could not send a sign-in code: {}", error.getClass().getSimpleName());
            }
        }));
    }

    @PostMapping("/auth/otp/verify")
    public Session verifyCode(@Valid @RequestBody CodeLogin body) {
        requireOtp();
        return codeUser(body.phone())
            .filter(u -> codes.redeem(body.phone(), body.code()))
            .map(this::session)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong or expired code"));
    }

    private void requireOtp() {
        if (!messenger.otpEnabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Code sign-in is not available");
        }
    }

    /** Owners and first-time accounts must use a password. */
    private Optional<User> codeUser(String phone) {
        return users.findByPhone(phone)
            .filter(u -> u.isActive() && u.getRole() != Role.ADMIN && !u.isMustChangePassword());
    }

    @PostMapping("/auth/password")
    @Transactional
    public Session changePassword(@Valid @RequestBody NewPassword body) {
        var user = users.lockById(access.currentId()).orElseThrow(Access::notFound);
        if (!passwords.matches(body.current(), user.getPasswordHash())) {
            throw bad("Current password is wrong");
        }
        if (body.password().equals(body.current())) throw bad("Choose a different password");
        user.setPasswordHash(passwords.encode(body.password()));
        user.setMustChangePassword(false);
        user.setTokenVersion(user.getTokenVersion() + 1);
        return session(users.save(user));
    }

    @GetMapping("/me")
    public UserView me() {
        return UserView.of(access.me());
    }

    private Session session(User user) {
        var claims = JwtClaimsSet.builder()
            .subject(user.getId().toString())
            .claim("ver", user.getTokenVersion())
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plus(Duration.ofHours(12)))
            .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new Session(jwt.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(), UserView.of(user));
    }
}

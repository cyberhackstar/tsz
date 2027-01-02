package in.sweatzone.security;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * One-time sign-in codes, held in memory: a restart only means asking for a new one.
 * A code lasts five minutes and five guesses. A number gets one a minute and five a day.
 */
@Component
public class OtpCodes {
    private record Entry(byte[] hash, Instant sentAt, LocalDate day, int sent, int guesses) {}

    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    public OtpCodes(Clock clock) {
        this.clock = clock;
    }

    /** A new code, or empty while the number is cooling down or out of codes for today. */
    public Optional<String> issue(String phone) {
        var code = String.format("%06d", random.nextInt(1_000_000));
        var issued = new boolean[1];
        entries.compute(phone, (key, old) -> {
            var now = clock.instant();
            var today = LocalDate.now(clock);
            int sent = old != null && old.day().equals(today) ? old.sent() : 0;
            if (sent >= 5 || (old != null && old.sentAt().plusSeconds(60).isAfter(now))) return old;
            issued[0] = true;
            return new Entry(hash(code), now, today, sent + 1, 0);
        });
        return issued[0] ? Optional.of(code) : Optional.empty();
    }

    /** True once for the right code. */
    public boolean redeem(String phone, String code) {
        var ok = new boolean[1];
        entries.computeIfPresent(phone, (key, e) -> {
            if (e.hash() == null || e.guesses() >= 5 || !e.sentAt().plusSeconds(300).isAfter(clock.instant())) return e;
            ok[0] = MessageDigest.isEqual(e.hash(), hash(code));
            return new Entry(ok[0] ? null : e.hash(), e.sentAt(), e.day(), e.sent(), e.guesses() + 1);
        });
        return ok[0];
    }

    private static byte[] hash(String code) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}

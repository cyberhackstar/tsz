package in.sweatzone.integrations;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.sweatzone.domain.ClubAlert;
import in.sweatzone.domain.PushSubscription;
import in.sweatzone.repo.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Sends each committed club alert to the recipient's subscribed devices. Off until VAPID keys are set. */
@Component
@Slf4j
public class Push {
    // Only real browser push services, so a subscription cannot point the server at another address.
    private static final List<String> HOSTS =
        List.of("fcm.googleapis.com", "push.services.mozilla.com", "push.apple.com", "notify.windows.com");

    private final PushSubscriptionRepo subscriptions;
    private final UserRepo users;
    private final ObjectMapper json;
    private final String publicKey, privateKey, subject;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NEVER).build();
    private final ExecutorService outbox = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(500), new ThreadPoolExecutor.DiscardPolicy());

    public Push(PushSubscriptionRepo subscriptions, UserRepo users, ObjectMapper json,
                @Value("${TSZ_VAPID_PUBLIC:}") String publicKey, @Value("${TSZ_VAPID_PRIVATE:}") String privateKey,
                @Value("${TSZ_VAPID_SUBJECT:}") String subject) {
        this.subscriptions = subscriptions;
        this.users = users;
        this.json = json;
        this.publicKey = publicKey;
        this.privateKey = privateKey;
        this.subject = subject;
        if (enabled()) {
            if (!subject.matches("(mailto:|https://)[^\"\\\\\\s]+")) throw new IllegalStateException("Set TSZ_VAPID_SUBJECT");
            WebPushCrypto.publicKey(WebPushCrypto.decode(publicKey));
        }
    }

    public boolean enabled() {
        return !publicKey.isBlank() && !privateKey.isBlank();
    }

    public String publicKey() {
        return enabled() ? publicKey : null;
    }

    public static boolean allowed(String endpoint) {
        try {
            var uri = URI.create(endpoint);
            var host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null && uri.getPort() == -1 && uri.getUserInfo() == null
                && HOSTS.stream().anyMatch(h -> host.equals(h) || host.endsWith("." + h));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void published(ClubAlert alert) {
        if (enabled()) outbox.execute(() -> deliver(alert));
    }

    private void deliver(ClubAlert alert) {
        try {
            var user = users.findById(alert.getRecipient()).orElse(null);
            if (user == null || !user.isActive()) return;
            var payload = json.writeValueAsBytes(Map.of("title", alert.getTitle(), "body", alert.getMessage(),
                "url", "/app/" + alert.getDestination()));
            for (var s : subscriptions.findByUserIdOrderByIdDesc(user.getId())) {
                // A password reset or ended session also ends notifications.
                if (s.getTokenVersion() != user.getTokenVersion()) subscriptions.delete(s);
                else post(s, payload);
            }
        } catch (Exception error) {
            log.warn("Push delivery failed: {}", error.getClass().getSimpleName());
        }
    }

    private void post(PushSubscription s, byte[] payload) {
        try {
            var uri = URI.create(s.getEndpoint());
            var body = WebPushCrypto.encrypt(payload, WebPushCrypto.decode(s.getP256dh()), WebPushCrypto.decode(s.getAuth()));
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .header("TTL", "86400").header("Content-Encoding", "aes128gcm").header("Content-Type", "application/octet-stream")
                .header("Authorization", WebPushCrypto.vapid("https://" + uri.getHost(), subject, publicKey, privateKey,
                    Instant.now().plus(Duration.ofHours(12))))
                .POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status == 404 || status == 410) subscriptions.delete(s);
        } catch (InterruptedException stop) {
            Thread.currentThread().interrupt();
        } catch (Exception error) {
            log.warn("Push service unavailable: {}", error.getClass().getSimpleName());
        }
    }
}

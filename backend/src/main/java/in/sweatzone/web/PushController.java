package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.PushSubscription;
import in.sweatzone.integrations.*;
import in.sweatzone.repo.PushSubscriptionRepo;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/push")
@RequiredArgsConstructor
public class PushController {
    private final PushSubscriptionRepo subscriptions;
    private final Push push;
    private final Access access;

    public record Config(boolean enabled, String key) {}
    public record Subscribe(@NotBlank @Size(max = 500) String endpoint, @NotBlank @Size(max = 100) String p256dh,
                            @NotBlank @Size(max = 40) String auth) {}
    public record Remove(@NotBlank @Size(max = 500) String endpoint) {}

    @GetMapping
    public Config config() {
        return new Config(push.enabled(), push.publicKey());
    }

    @PutMapping
    @Transactional
    public void subscribe(@Valid @RequestBody Subscribe body) {
        if (!push.enabled()) throw bad("Notifications are not set up");
        if (!Push.allowed(body.endpoint())) throw bad("Unsupported push service");
        try {
            WebPushCrypto.publicKey(WebPushCrypto.decode(body.p256dh()));
            if (WebPushCrypto.decode(body.auth()).length != 16) throw bad("Invalid subscription");
        } catch (IllegalArgumentException invalid) {
            throw bad("Invalid subscription");
        }
        var me = access.me();
        // One browser belongs to whoever subscribed it last.
        var s = subscriptions.findByEndpoint(body.endpoint()).orElseGet(PushSubscription::new);
        s.setUserId(me.getId());
        s.setTokenVersion(me.getTokenVersion());
        s.setEndpoint(body.endpoint());
        s.setP256dh(body.p256dh());
        s.setAuth(body.auth());
        subscriptions.save(s);
        subscriptions.findByUserIdOrderByIdDesc(me.getId()).stream().skip(5).forEach(subscriptions::delete);
    }

    @PostMapping("/remove")
    @Transactional
    public void remove(@Valid @RequestBody Remove body) {
        subscriptions.findByEndpoint(body.endpoint()).filter(s -> s.getUserId() == access.currentId())
            .ifPresent(subscriptions::delete);
    }
}

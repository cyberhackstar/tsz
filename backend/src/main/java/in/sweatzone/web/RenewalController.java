package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import com.fasterxml.jackson.databind.*;
import in.sweatzone.billing.*;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import java.io.IOException;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RenewalController {
    private final MembershipRepo plans;
    private final RenewalRepo renewals;
    private final UserRepo users;
    private final Access access;
    private final PaymentLedger ledger;
    private final PaymentLinks links;
    private final ObjectMapper json;
    private final Clock clock;

    public record Checkout(boolean enabled, String url, String plan, int amount, String status) {}

    @GetMapping("/renewals")
    @PreAuthorize("hasRole('MEMBER')")
    public Checkout current() {
        var pending = renewals.findFirstByMemberIdAndStatusOrderByCreatedAtDesc(access.me().getId(), "created");
        return pending.map(this::view).orElseGet(() -> new Checkout(links.enabled(),null,null,0,"none"));
    }

    @PostMapping("/renewals/{planId}")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public Checkout start(@PathVariable Long planId) {
        var member = users.lockById(access.currentId()).orElseThrow(Access::notFound);
        var pending = renewals.findFirstByMemberIdAndStatusOrderByCreatedAtDesc(member.getId(),"created");
        if (pending.isPresent()) return sync(member,pending.get());
        var plan = plans.findById(planId).filter(p -> p.isActive() && p.getPrice()>0)
            .orElseThrow(() -> bad("Choose an active paid plan"));
        var renewal = new Renewal();
        renewal.setReference("tsz_" + UUID.randomUUID().toString().replace("-", ""));
        renewal.setMemberId(member.getId());
        renewal.setMembershipId(planId);
        renewal.setPlanName(plan.getName());
        renewal.setRupees(plan.getPrice());
        renewal.setMonths(plan.getMonths());
        renewal.setCreatedAt(clock.instant());
        var link = links.create(renewal);
        renewal.setLinkId(link.path("id").asText());
        validate(renewal, link);
        renewal.setUrl(link.path("short_url").asText());
        renewal.setStatus("created");
        return view(renewals.save(renewal));
    }

    @PostMapping("/renewals/refresh")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public Checkout refresh() {
        var member = users.lockById(access.currentId()).orElseThrow(Access::notFound);
        return renewals.findFirstByMemberIdAndStatusOrderByCreatedAtDesc(member.getId(), "created")
            .map(r -> sync(member,r)).orElseGet(this::current);
    }

    @PostMapping("/public/razorpay/webhook")
    @Transactional
    public void webhook(@RequestBody byte[] body,
            @RequestHeader(value="X-Razorpay-Signature", required=false) String signature) throws IOException {
        links.verify(body,signature);
        var event = json.readTree(body);
        if (!"payment_link.paid".equals(event.path("event").asText())) return;
        var link = event.path("payload").path("payment_link").path("entity");
        var ref = link.path("reference_id").asText();
        if (!ref.startsWith("tsz_")) return;
        var id = renewals.memberForReference(ref).orElseThrow(Access::notFound);
        var member = users.lockById(id).orElseThrow(Access::notFound);
        var renewal = renewals.findById(ref).orElseThrow(Access::notFound);
        validate(renewal,link);
        if (renewal.getPaymentId()==null) {
            // Fetch the authenticated provider state. No browser callback can credit membership.
            var result = sync(member,renewal);
            if (!"paid".equals(result.status())) throw bad("Payment is not yet confirmed");
        }
    }

    private Checkout sync(User member, Renewal renewal) {
        var link = links.fetch(renewal.getLinkId());
        validate(renewal,link);
        String status = link.path("status").asText();
        if ("paid".equals(status)) {
            if (link.path("amount_paid").asLong(-1) != renewal.getRupees()*100L) throw bad("Amount mismatch");
            var payment = ledger.record(member,renewal.getMembershipId(),renewal.getPlanName(),renewal.getMonths(),
                renewal.getRupees(),"Razorpay",renewal.getReference(),null);
            renewal.setPaymentId(payment.getId());
        } else if (!"created".equals(status) && !"expired".equals(status) && !"cancelled".equals(status)) {
            throw bad("Payment pending review. Contact the front desk.");
        }
        renewal.setStatus(status);
        return view(renewal);
    }

    private void validate(Renewal renewal, JsonNode link) {
        if (!renewal.getReference().equals(link.path("reference_id").asText()) ||
            !renewal.getLinkId().equals(link.path("id").asText()) ||
            !"INR".equals(link.path("currency").asText()) ||
            link.path("amount").asLong(-1) != renewal.getRupees()*100L) throw bad("Unexpected payment link details");
    }

    private Checkout view(Renewal renewal) {
        return new Checkout(links.enabled(), "created".equals(renewal.getStatus()) && links.enabled()?renewal.getUrl():null,
            renewal.getPlanName(),renewal.getRupees(),renewal.getStatus());
    }
}

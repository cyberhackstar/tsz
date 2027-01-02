package in.sweatzone.billing;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import java.time.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class PaymentLedger {
    private final PaymentRepo payments;
    private final Clock clock;

    /** The caller holds a write lock on the member until the receipt and validity commit together. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Payment record(User member, Long planId, String planName, int months, int rupees, String mode, String key) {
        var existing = payments.findByRequestKey(key);
        if (existing.isPresent()) {
            var prior = existing.get();
            if (!member.getId().equals(prior.getMemberId()) || !planId.equals(prior.getMembershipId())
                    || !mode.equals(prior.getMode())) throw bad("This receipt reference is already used");
            return prior;
        }
        var today = LocalDate.now(clock);
        var from = member.getValidUntil() != null && !member.getValidUntil().isBefore(today)
            ? member.getValidUntil() : today;
        member.setValidUntil(from.plusMonths(months));
        var payment = new Payment();
        payment.setRequestKey(key);
        payment.setMemberId(member.getId());
        payment.setBranchId(member.getBranchId());
        payment.setCoachId(member.getTrainerId());
        payment.setMembershipId(planId);
        payment.setAmount(rupees);
        payment.setMode(mode);
        payment.setMembershipName(planName);
        payment.setPaidOn(today);
        payment.setValidUntil(member.getValidUntil());
        return payments.save(payment);
    }
}

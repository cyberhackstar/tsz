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
    private final MembershipHistory history;
    private final MembershipChangeRepo changes;
    private final BookingRepo bookings;
    private final AppointmentRepo appointments;
    private final PaymentRepo payments;
    private final Clock clock;

    /** The caller holds a write lock on the member until the receipt and validity commit together. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Payment record(User member, Long planId, String planName, int months, int rupees, String mode, String key, LocalDate activation) {
        var existing = payments.findByRequestKey(key);
        if (existing.isPresent()) {
            var prior = existing.get();
            if (!member.getId().equals(prior.getMemberId()) || !planId.equals(prior.getMembershipId())
                    || !mode.equals(prior.getMode())) throw bad("This receipt reference is already used");
            return prior;
        }
        var today = LocalDate.now(clock);
        var start=member.getValidFrom();
        var end=member.getValidUntil();
        boolean starting=end==null || end.isBefore(today);
        var from=starting ? (activation==null ? today : activation) : end;
        if (starting) member.setValidFrom(from);
        if (from.plusMonths(months).getYear()>9999) throw bad("Review the current membership end date.");
        member.setValidUntil(from.plusMonths(months));
        var payment = new Payment();
        payment.setAddedDays((int) java.time.temporal.ChronoUnit.DAYS.between(from, member.getValidUntil()));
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
        var saved=payments.save(payment);
        history.record(member,"Razorpay".equals(mode) ? "Online renewal" : "Offline payment",
            planName+" · "+mode+" · ₹"+rupees,start,end,saved);
        return saved;
    }

    /**
     * Records a full refund as a negative entry dated today and takes back the days the receipt added.
     * It moves no money. The caller holds the member lock.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Payment refund(User member, Payment original, String reason) {
        if (original.getRefundOf() != null || original.getAmount() <= 0) throw bad("Only a paid receipt can be refunded");
        if (original.isRefunded()) throw bad("This receipt is already refunded");
        if (original.isTraining()) throw bad("Session pack refunds are not supported yet");
        var today = LocalDate.now(clock);
        if (member.getPauseThrough() != null && !member.getPauseThrough().isBefore(today)) {
            throw bad("End or cancel the membership pause first");
        }
        var start=member.getValidFrom();
        var end=member.getValidUntil();
        if (original.getAddedDays() != null && member.getValidUntil() != null) {
            // Undo the actual period for the latest sale, including future activations.
            // Preserve subsequent credits by falling back to the recorded day delta for older entries.
            var latest=changes.findFirstByTargetIdOrderByIdDesc(member.getId())
                .filter(change->original.getId().equals(change.getReceiptId()));
            var revised=latest.isPresent()?latest.get().getBeforeEnd():end.minusDays(original.getAddedDays());
            var cutoff = revised==null || revised.isBefore(today) ? today : revised.plusDays(1);
            if (bookings.existsByMemberIdAndDateAfter(member.getId(),cutoff.minusDays(1)) ||
                    appointments.existsByMemberIdAndStartsAtGreaterThanEqual(member.getId(),cutoff.atStartOfDay()))
                throw bad("Check class and personal training reservations before shortening the membership");
            if(latest.isPresent()) member.setValidFrom(latest.get().getBeforeStart());
            else if(start!=null && revised.isBefore(start))
                throw bad("Review membership dates before reversing these days.");
            member.setValidUntil(revised);
        }
        original.setRefunded(true);
        var entry = new Payment();
        entry.setRequestKey("refund_" + original.getId());
        entry.setRefundOf(original.getId());
        entry.setRefundReason(reason);
        entry.setMemberId(original.getMemberId());
        entry.setBranchId(original.getBranchId());
        entry.setCoachId(original.getCoachId());
        entry.setMembershipId(original.getMembershipId());
        entry.setMembershipName(original.getMembershipName());
        entry.setMode(original.getMode());
        entry.setAmount(-original.getAmount());
        entry.setPaidOn(today);
        entry.setValidUntil(member.getValidUntil());
        var saved=payments.save(entry);
        history.record(member,"Refund",reason,start,end,saved);
        return saved;
    }
}

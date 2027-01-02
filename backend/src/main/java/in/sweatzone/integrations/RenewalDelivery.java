package in.sweatzone.integrations;

import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import java.time.*;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component @RequiredArgsConstructor
public class RenewalDelivery {
    private final RenewalNoticeRepo notices;
    private final UserRepo users;
    private final RenewalMail mail;
    private final TransactionTemplate tx;
    private final Clock clock;

    public static boolean eligible(User m,LocalDate expiry,String email,boolean byEmail) {
        return m.getRole()==Role.MEMBER && m.isActive() && expiry.equals(m.getValidUntil())
            && (!byEmail || m.isEmailOptIn() && email!=null && email.equals(m.getEmail()));
    }

    @Scheduled(initialDelay=30000,fixedDelay=15000)
    public void deliver() {
        if(!mail.enabled()) return;
        for(var pending:notices.findTop10ByStatusOrderById("QUEUED")) deliver(pending.getId());
    }

    // Commit a non-retryable claim before SMTP. A crash or an uncertain handoff needs manual review.
    void deliver(Long id) {
        var claim=tx.execute(status->{
            var n=notices.lockById(id).orElseThrow();
            if(!"QUEUED".equals(n.getStatus())) return null;
            var member=users.lockById(n.getMemberId()).orElseThrow();
            if(!n.getRequestedOn().equals(LocalDate.now(clock)) ||
                    !eligible(member,n.getExpiry(),n.getAddress(),true)) {
                n.setStatus("SKIPPED");
                n.setAddress(null);
                return null;
            }
            n.setStatus("CHECK");
            var address=n.getAddress();
            n.setAddress(null);
            return new Envelope(address,n.getExpiry());
        });
        if(claim==null) return;
        try {
            mail.send(claim.to(),claim.expiry());
        } catch(RuntimeException uncertain) {
            return; // CHECK remains visible. Do not log contact data or SMTP exceptions.
        }
        tx.executeWithoutResult(status->notices.lockById(id).orElseThrow().setStatus("ACCEPTED"));
    }

    private record Envelope(String to,LocalDate expiry) {}
}

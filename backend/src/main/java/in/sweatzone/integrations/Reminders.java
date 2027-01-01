package in.sweatzone.integrations;

import java.time.*;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@EnableScheduling
@RequiredArgsConstructor
@Slf4j
public class Reminders {
    private final Clock clock;
    private final UserRepo users;
    private final DeliveryRepo deliveries;
    private final Messenger messenger;
    private final TransactionTemplate tx;

    @Scheduled(cron="0 0 10-17 * * *",zone="Asia/Kolkata")
    public void remind() {
        if(!messenger.enabled()) return;
        var deadline=LocalDate.now(clock).plusDays(3);
        for(var member:users.findByActiveTrueAndRemindersTrueAndValidUntil(deadline)) {
            try {
                submit(member.getId(),deadline);
            } catch(DataIntegrityViolationException duplicate) {
                if(!deliveries.existsByMemberIdAndExpiry(member.getId(),deadline)) throw duplicate;
            }
        }
    }

    // Commit an exclusive claim before network I/O. An ambiguous timeout must never trigger a duplicate.
    private void submit(long id,LocalDate expiry) {
        var claim=tx.execute(status->{
            var member=users.lockById(id).orElseThrow();
            if(!eligible(member,expiry) || deliveries.existsByMemberIdAndExpiry(id,expiry)) return null;
            var d=new Delivery();
            d.setRequestedAt(LocalDateTime.now(clock));
            d.setState("PENDING");
            d.setMemberId(id);
            d.setExpiry(expiry);
            return deliveries.save(d);
        });
        if(claim==null) return;
        var fresh=users.findById(id).orElseThrow();
        if(!eligible(fresh,expiry)) claim.setState("SKIPPED");
        else {
            try {
                claim.setState(messenger.send(fresh.getPhone(),expiry)?"ACCEPTED":"CHECK");
            } catch(RuntimeException unknown) {
                log.warn("Review delivery record {} before any manual contact",claim.getId());
                claim.setState("CHECK");
            }
        }
        deliveries.save(claim);
    }

    private boolean eligible(User user,LocalDate expiry) {
        return user.getRole()==Role.MEMBER && user.isActive() && user.isReminders() && expiry.equals(user.getValidUntil());
    }
}

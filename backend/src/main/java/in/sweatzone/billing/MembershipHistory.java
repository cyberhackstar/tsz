package in.sweatzone.billing;

import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import java.time.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
@Transactional(propagation=Propagation.MANDATORY)
public class MembershipHistory {
    private final MembershipChangeRepo changes;
    private final Clock clock;
    private final Access access;

    public void record(User target, String action, String reason, LocalDate start, LocalDate end, Payment receipt) {
        if(target.getRole()==Role.MEMBER) target.setMembershipRevision(target.getMembershipRevision()+1);
        boolean online=receipt!=null && receipt.getRefundOf()==null && "Razorpay".equals(receipt.getMode());
        changes.save(new MembershipChange(target,online?null:access.me(),action,reason,start,end,
            receipt==null?null:receipt.getId(),LocalDateTime.now(clock).withNano(0)));
    }

    public void changeEnd(User member,LocalDate end,String action) {
        var previous=member.getValidUntil();
        member.setValidUntil(end);
        record(member,action,action,member.getValidFrom(),previous,null);
    }
}

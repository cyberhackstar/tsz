package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.*;
import in.sweatzone.integrations.*;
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

@RestController @RequiredArgsConstructor
@RequestMapping("/api/renewal-notices")
@PreAuthorize("hasRole('ADMIN')")
public class NoticeController {
    private final RenewalNoticeRepo notices;
    private final UserRepo users;
    private final Alerts alerts;
    private final Access access;
    private final RenewalMail mail;
    private final Clock clock;

    public record Recipient(@NotNull Long memberId,@NotNull LocalDate expiry,@Email @Size(max=254) String email) {}
    public record Batch(@NotNull @Pattern(regexp="EMAIL|IN_APP") String channel,
                        @NotEmpty @Size(max=50) List<@Valid @NotNull Recipient> recipients) {}
    public record Log(boolean emailEnabled,List<RenewalNotice> recent) {}
    public record Summary(int accepted,int skipped) {}

    @GetMapping
    public Log list() {
        return new Log(mail.enabled(),notices.findFirst50ByOrderByIdDesc());
    }

    @PostMapping @Transactional
    public Summary queue(@Valid @RequestBody Batch batch) {
        boolean email="EMAIL".equals(batch.channel());
        if(email && !mail.enabled()) throw bad("Set up an SMTP sender before sending email.");
        var now=LocalDateTime.now(clock);
        var day=now.toLocalDate();
        int count=0;
        for(var row:batch.recipients().stream().sorted(Comparator.comparing(Recipient::memberId)).toList()) {
            var member=users.lockById(row.memberId()).orElse(null);
            if(member==null || !RenewalDelivery.eligible(member,row.expiry(),row.email(),email)
                || notices.existsByMemberIdAndExpiryAndRequestedOnAndChannel(row.memberId(),row.expiry(),day,batch.channel()))
                continue;
            var n=new RenewalNotice();
            n.setActorId(access.currentId());
            n.setMemberId(row.memberId());
            n.setChannel(batch.channel());
            n.setRequestedOn(day);
            n.setCreatedAt(now);
            n.setExpiry(row.expiry());
            if(email) {
                n.setAddress(member.getEmail());
                n.setStatus("QUEUED");
            } else {
                alerts.send(row.memberId(),"Membership reminder",RenewalMail.message(row.expiry()),"me/payments");
                n.setStatus("POSTED");
            }
            notices.save(n);
            count++;
        }
        return new Summary(count,batch.recipients().size()-count);
    }
}

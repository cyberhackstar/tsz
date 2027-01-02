package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;

import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/benefits")
@RequiredArgsConstructor
public class BenefitsController {
    private final Alerts alerts;
    private final Access access;
    private final in.sweatzone.billing.MembershipHistory dateHistory;
    private final Clock clock;
    private final UserRepo users;
    private final BenefitRulesRepo rules;
    private final MembershipPauseRepo pauses;
    private final BookingRepo bookings;
    private final AppointmentRepo appointments;
    private final AttendanceRepo attendance;
    private final GatePassRepo passes;
    private final LeadRepo leads;
    private final PaymentRepo payments;

    public record Limits(@NotNull @Min(0) @Max(90) Integer pauseDays, @NotNull @Min(0) @Max(60) Integer referralDays,
                         @NotNull Long version) {}
    public record Period(@NotNull LocalDate startsOn, @NotNull LocalDate endsOn) {}
    public record Decision(@NotNull @Pattern(regexp="APPROVED|DECLINED") String state) {}
    public record RequestView(MembershipPause pause, String member, String state) {}
    public record Receipt(long id, int amount, LocalDate paidOn, String plan) {}
    public record Referral(long leadId, long inviterId, String inviter, Long memberId, String visitor,
                           String state, int days, LocalDate awarded, Receipt receipt) {}
    public record Desk(BenefitRules rules, List<RequestView> requests, List<Referral> referrals) {}
    public record MyBenefits(BenefitRules rules, List<RequestView> requests, String code, boolean eligible,
                             int enquiries, long paid, int earned, LocalDate validUntil) {}
    public record Invite(String code) {}

    @GetMapping("/mine")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional(readOnly=true)
    public MyBenefits mine() {
        var me = access.me();
        var invites = leads.findByReferrerIdOrderByIdDesc(me.getId());
        var conversions = paid(invites);
        var earned = invites.stream().filter(l->l.getRewardedOn()!=null).mapToInt(Lead::getRewardDays).sum();
        var history = pauses.findByMemberIdOrderByIdDesc(me.getId()).stream().map(p->view(p,me.getName())).toList();
        return new MyBenefits(rules.policy(),history,me.getInviteCode(),me.canAttend(LocalDate.now(clock)),
            invites.size(),conversions.size(),earned,me.getValidUntil());
    }

    @PostMapping("/invite")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public Invite invite() {
        var member = users.lockById(access.currentId()).orElseThrow(Access::notFound);
        if (!member.canAttend(LocalDate.now(clock))) throw bad("Invitations require an active membership");
        if (member.getInviteCode()==null) member.setInviteCode(UUID.randomUUID().toString());
        return new Invite(member.getInviteCode());
    }

    @DeleteMapping("/invite")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void revoke() {
        users.lockById(access.currentId()).orElseThrow(Access::notFound).setInviteCode(null);
    }

    @GetMapping("/desk")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly=true)
    public Desk desk() {
        var members=users.findByRoleOrderByName(Role.MEMBER).stream().collect(Collectors.toMap(User::getId,User::getName));
        var requests=pauses.findAllByOrderByIdDesc().stream().map(p->view(p,members.get(p.getMemberId()))).toList();
        var invites=leads.findByReferrerIdIsNotNullOrderByIdDesc();
        var receipts=payments.firstReferralReceipts().stream().collect(Collectors.toMap(Payment::getMemberId,
                p->new Receipt(p.getId(),p.getAmount(),p.getPaidOn(),p.getMembershipName())));
        var referrals=invites.stream().map(l->{
            var receipt=receipts.get(l.getMemberId());
            String state=l.getRewardedOn()!=null ? "CREDITED" : l.getMemberId()==null ? l.getStatus() :
                receipt!=null ? "PAID" : "ENROLLED";
            return new Referral(l.getId(),l.getReferrerId(),members.get(l.getReferrerId()),l.getMemberId(),l.getName(),
                state,l.getRewardDays(),l.getRewardedOn(),receipt);
        }).toList();
        return new Desk(rules.policy(),requests,referrals);
    }

    private RequestView view(MembershipPause p,String name) {
        var today=LocalDate.now(clock);
        String state=p.getState();
        if (p.expiredOn(today)) state="EXPIRED";
        if ("APPROVED".equals(state))
            state=p.getEndsOn().isBefore(today)?"COMPLETED":p.getStartsOn().isAfter(today)?"SCHEDULED":"ACTIVE";
        return new RequestView(p,name,state);
    }

    private Set<Long> paid(List<Lead> prospects) {
        var ids=prospects.stream().map(Lead::getMemberId).filter(Objects::nonNull).distinct().toList();
        return ids.isEmpty()? Set.of() : payments.paidAccounts(ids);
    }

    @PutMapping("/rules")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public BenefitRules policy(@Valid @RequestBody Limits form) {
        var settings=rules.lockRules();
        if (settings.getVersion()!=form.version()) throw bad("Rules changed. Refresh before saving.");
        settings.setPauseDays(form.pauseDays());
        settings.setReferralDays(form.referralDays());
        return rules.saveAndFlush(settings);
    }

    @PostMapping("/referrals/{id}/credit")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public LocalDate credit(@PathVariable long id) {
        var lead=leads.lockById(id).filter(l->l.getReferrerId()!=null).orElseThrow(Access::notFound);
        if (lead.getRewardedOn()!=null) return lead.getRewardExpiry();
        if (lead.getRewardDays()<=0 || lead.getMemberId()==null || lead.getMemberId().equals(lead.getReferrerId())
                || !payments.existsByMemberIdAndTrainingFalseAndRefundedFalseAndAmountGreaterThan(lead.getMemberId(),0))
            throw bad("A qualifying paid membership is required");
        var member=users.lockById(lead.getReferrerId()).filter(m->m.getRole()==Role.MEMBER && m.isActive())
            .orElseThrow(()->bad("Check the referring account"));
        var today=LocalDate.now(clock);
        if (member.getPhone().equals(lead.getPhone())) throw bad("Self-referrals are not eligible");
        if (member.getValidUntil()==null || member.getValidUntil().isBefore(today))
            throw bad("Renew the referring membership first");
        dateHistory.changeEnd(member,member.getValidUntil().plusDays(lead.getRewardDays()),"Referral reward");
        lead.setRewardedOn(today);
        lead.setRewardExpiry(member.getValidUntil());
        alerts.send(member.getId(),"Referral reward added",lead.getRewardDays()+" extra days. Membership valid through "+member.getValidUntil()+".","benefits");
        return member.getValidUntil();
    }

    @PostMapping("/pauses")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public MembershipPause request(@RequestBody @Valid Period form) {
        var member=users.lockById(access.currentId()).orElseThrow(Access::notFound);
        var today=LocalDate.now(clock);
        if (pauses.existsByMemberIdAndStateAndStartsOnGreaterThanEqual(member.getId(),"PENDING",today))
            throw bad("You already have an open request");
        var item=new MembershipPause();
        item.setMemberId(member.getId());
        item.setRequestedOn(today);
        item.setStartsOn(form.startsOn());
        item.setEndsOn(form.endsOn());
        item.setState("PENDING");
        check(member,item);
        return pauses.save(item);
    }

    // Recheck while holding the same member lock used by attendance and reservations.
    private void check(User m,MembershipPause p) {
        var today=LocalDate.now(clock);
        var start=p.getStartsOn();
        var end=p.getEndsOn();
        if(start.isBefore(today) || (m.getValidFrom()!=null && start.isBefore(m.getValidFrom())) || end.isBefore(start) || m.getValidUntil()==null || end.isAfter(m.getValidUntil())
                || !m.isActive()) throw bad("Choose dates from today through the current membership expiry");
        if(m.getPauseThrough()!=null && !m.getPauseThrough().isBefore(today))
            throw bad("An approved pause is still open");
        long used=pauses.findByMemberIdOrderByIdDesc(m.getId()).stream()
            .filter(previous->previous.getStartsOn().getYear()==start.getYear())
            .mapToLong(MembershipPause::getCreditedDays).sum();
        if(used+p.length()>rules.policy().getPauseDays()) throw bad("The annual pause allowance would be exceeded");
        if(start.equals(today) && attendance.existsByMemberIdAndDate(m.getId(),today))
            throw bad("Already checked in today. Start the pause tomorrow.");
        if(bookings.existsByMemberIdAndDateBetween(m.getId(),start,end) ||
           !appointments.findByMemberIdAndStartsAtBetween(m.getId(),start.atStartOfDay(),end.atTime(LocalTime.MAX)).isEmpty())
            throw bad("A class, waitlist or private session overlaps. Cancel it first or choose other dates.");
    }

    @DeleteMapping("/pauses/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void withdraw(@PathVariable long id) {
        var item=pauses.lockById(id).filter(p->p.getMemberId()==access.currentId()).orElseThrow(Access::notFound);
        if(!"PENDING".equals(item.getState())) throw bad("This request is already closed");
        item.setState("WITHDRAWN");
    }

    @PostMapping("/pauses/{id}/review")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void review(@PathVariable long id,@RequestBody @Valid Decision form) {
        var item=pauses.lockById(id).orElseThrow(Access::notFound);
        var today=LocalDate.now(clock);
        if(!"PENDING".equals(item.getState()) || item.expiredOn(today)) throw bad("This request is no longer pending");
        if("APPROVED".equals(form.state())) {
            var m=users.lockById(item.getMemberId()).orElseThrow(Access::notFound);
            check(m,item);
            m.setPauseFrom(item.getStartsOn());
            m.setPauseThrough(item.getEndsOn());
            item.setCreditedDays(Math.toIntExact(item.length()));
            dateHistory.changeEnd(m,m.getValidUntil().plusDays(item.getCreditedDays()),"Pause approved");
            passes.deleteById(m.getId());
        }
        item.setState(form.state());
        alerts.send(item.getMemberId(),"Pause "+form.state().toLowerCase(Locale.ROOT),item.getStartsOn()+" to "+item.getEndsOn()+". Review your membership dates.","benefits");
        item.setReviewedBy(access.currentId());
        item.setReviewedOn(today);
    }

    @PostMapping("/pauses/{id}/resume")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void resume(@PathVariable long id) {
        var item=pauses.lockById(id).orElseThrow(Access::notFound);
        var today=LocalDate.now(clock);
        if(!"APPROVED".equals(item.getState()) || item.getEndsOn().isBefore(today))
            throw bad("No open pause on these dates");
        var m=users.lockById(item.getMemberId()).orElseThrow(Access::notFound);
        int used=(int)Math.max(0,ChronoUnit.DAYS.between(item.getStartsOn(),today));
        var revised=m.getValidUntil().minusDays(item.getCreditedDays()-used);
        if(bookings.existsByMemberIdAndDateAfter(m.getId(),revised) ||
               appointments.existsByMemberIdAndStartsAtGreaterThanEqual(m.getId(),revised.plusDays(1).atStartOfDay()))
            throw bad("A reservation relies on the extra days. Reschedule it before resuming.");
        m.setPauseFrom(null);
        m.setPauseThrough(null);
        dateHistory.changeEnd(m,revised,"Pause ended");
        item.setCreditedDays(used);
        item.setState("RESUMED");
        alerts.send(m.getId(),"Membership resumed","New expiry · "+revised,"benefits");
        item.setReviewedBy(access.currentId());
        item.setReviewedOn(today);
    }
}

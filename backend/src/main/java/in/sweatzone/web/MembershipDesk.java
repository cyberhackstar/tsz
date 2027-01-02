package in.sweatzone.web;

import static in.sweatzone.security.Access.*;
import in.sweatzone.billing.MembershipHistory;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/membership-desk")
@RequiredArgsConstructor
public class MembershipDesk {
    private final UserRepo users;
    private final Access access;
    private final BookingRepo bookings;
    private final AppointmentRepo appointments;
    private final AttendanceRepo attendance;
    private final RenewalRepo renewals;
    private final MembershipHistory history;
    private final MembershipChangeRepo changes;
    private final Clock clock;
    private final Alerts alerts;

    public record Grants(@NotNull Boolean editDates,@NotNull Boolean takePayments,@NotNull Long revision) {}
    public record Dates(@NotNull LocalDate start,@NotNull LocalDate end,@NotBlank @Size(max=250) String reason,
                        @NotNull Long revision) {}
    public record Events(List<MembershipChange> rows,boolean more) {}

    @GetMapping("/history")
    @PreAuthorize("hasRole('ADMIN')")
    public Events events(@RequestParam(defaultValue="0") long target,@RequestParam(defaultValue="0") int page) {
        if(page<0 || page>1000000) throw bad("Invalid page");
        var result=changes.history(target,PageRequest.of(page,25));
        return new Events(result.getContent(),result.hasNext());
    }

    @PutMapping("/trainers/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Grants grants(@PathVariable Long id,@RequestBody @Valid Grants settings) {
        var trainer=users.lockById(id).filter(t->t.getRole()==Role.TRAINER).orElseThrow(Access::notFound);
        checkRevision(trainer.getAccessRevision(),settings.revision());
        if(!trainer.isActive() && (settings.takePayments() || settings.editDates()))
            throw bad("Unblock the trainer before granting access.");
        if(trainer.isEditDates()!=settings.editDates() || trainer.isTakePayments()!=settings.takePayments()){
            String reason="Dates "+state(trainer.isEditDates())+" → "+state(settings.editDates())
                +", receipts "+state(trainer.isTakePayments())+" → "+state(settings.takePayments());
            trainer.setEditDates(settings.editDates());
            trainer.setTakePayments(settings.takePayments());
            trainer.setAccessRevision(trainer.getAccessRevision()+1);
            history.record(trainer,"Trainer permissions",reason,null,null,null);
        }
        return new Grants(trainer.isEditDates(),trainer.isTakePayments(),trainer.getAccessRevision());
    }

    private String state(boolean value) {return value?"on":"off";}

    // Evaluate the grants on the database row for every write, even for an existing login.
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.MANDATORY)
    public User lockMember(Long id,boolean payment) {
        var actor=users.lockById(access.currentId()).orElseThrow(Access::notFound);
        if(!actor.isActive() || !(actor.getRole()==Role.ADMIN || actor.getRole()==Role.TRAINER &&
             (payment ? actor.isTakePayments():actor.isEditDates())))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Ask the owner for membership access.");
        var m=users.lockById(id).filter(u->u.getRole()==Role.MEMBER).orElseThrow(Access::notFound);
        if(actor.getRole()==Role.TRAINER && !actor.getId().equals(m.getTrainerId())) throw notFound();
        return m;
    }

    public void checkRevision(long current,long expected) {
        if(current!=expected) throw new ResponseStatusException(HttpStatus.CONFLICT,
            "The record has changed. Refresh before saving.");
    }

    public void available(User m) {
        if(!m.isActive()) throw bad("The account is blocked.");
        if(renewals.findFirstByMemberIdAndStatusOrderByCreatedAtDesc(m.getId(),"created").isPresent())
            throw bad("An online payment is pending. Ask the member to refresh Payments before changing membership.");
    }

    @PutMapping("/members/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TRAINER')")
    @Transactional
    public UserView dates(@PathVariable Long id,@Valid @RequestBody Dates form) {
        var m=lockMember(id,false);
        checkRevision(m.getMembershipRevision(),form.revision());
        available(m);
        var today=LocalDate.now(clock);
        var start=form.start();
        var end=form.end();
        if(start.getYear()<1900 || end.getYear()>9999 || start.isAfter(end))
            throw bad("Choose a valid membership period.");
        if(start.equals(m.getValidFrom()) && end.equals(m.getValidUntil())) throw bad("No change to save.");
        if(m.getPauseThrough()!=null && !m.getPauseThrough().isBefore(today))
            throw bad("Resolve the current or scheduled pause before adjusting the dates.");
        var last=end.isBefore(today)?today.minusDays(1):end;
        if(bookings.existsByMemberIdAndDateAfter(id,last)
            || appointments.existsByMemberIdAndStartsAtGreaterThanEqual(id,last.plusDays(1).atStartOfDay())
            || start.isAfter(today) && (bookings.existsByMemberIdAndDateBetween(id,today,start.minusDays(1))
            || !appointments.findByMemberIdAndStartsAtBetween(id,today.atStartOfDay(),start.atStartOfDay().minusNanos(1000)).isEmpty()))
            throw bad("Move or cancel class, waitlist and private bookings outside these dates first.");
        if((start.isAfter(today) || end.isBefore(today)) && attendance.existsByMemberIdAndDate(id,today))
            throw bad("This member already checked in today. Include today in the period.");
        var previousStart=m.getValidFrom();
        var previousEnd=m.getValidUntil();
        m.setValidFrom(start);
        m.setValidUntil(end);
        history.record(m,previousEnd==null?"Dates set":"Dates adjusted",form.reason().strip(),previousStart,previousEnd,null);
        alerts.send(id,"Membership dates updated","Your membership runs from "+start+" through "+end+". Contact the desk if this looks wrong.","me/overview");
        return UserView.of(m,access.me().getRole()==Role.ADMIN);
    }
}

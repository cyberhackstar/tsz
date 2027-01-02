package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import static in.sweatzone.security.Access.notFound;

import in.sweatzone.domain.*;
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

import java.util.stream.IntStream;

/** Enquiries, announcements and the dashboard numbers. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DeskController {
    private final MembershipPauseRepo pauses;
    private final BenefitRulesRepo rules;
    private final LeadRepo leads;
    private final AnnouncementRepo announcements;
    private final UserRepo users;
    private final PaymentRepo payments;
    private final ExpenseRepo expenses;
    private final AttendanceRepo attendance;
    private final Clock clock;
    private final Locations locations;
    private final PeopleController people;

    public record LeadForm(@NotBlank @Size(max = 80) String name,
            @NotBlank @Pattern(regexp = "[6-9][0-9]{9}", message = "Enter a 10-digit mobile number") String phone,
            @Size(max = 100) String goal, LocalDate visitDate,
            @Pattern(regexp = "Morning|Afternoon|Evening|Any time") String preference, Long branchId,
            @Pattern(regexp="[a-zA-Z0-9 _.-]{1,60}") String source, @Size(max=36) String invite, @Valid Intake intake) {}
    public record LeadStatus(@Pattern(regexp = "NEW|CONTACTED|TOUR|JOINED|CLOSED") @NotNull String status, LocalDate followUp, @Size(max=500) String notes) {}
    public record Note(@NotBlank @Size(max = 120) String title, @NotBlank @Size(max = 1000) String body) {}
    public record Day(LocalDate date, long visits) {}
    public record Month(String month, long income, long expense) {}
    public record Dashboard(long activeMembers, long expiringSoon, long expired, long newLeads,
            long checkInsToday, List<Day> week, List<Month> months,long paused,long requests,long rewards) {}

    @PostMapping("/public/leads")
    @Transactional
    public void enquire(@Valid @RequestBody LeadForm form) {
        if (form.visitDate() != null && form.visitDate().isBefore(LocalDate.now(clock))) {
            throw bad("Choose today or a future date");
        }
        var lead = new Lead();
        if(form.intake()!=null) form.intake().capture(lead);
        lead.setVisitDate(form.visitDate());
        lead.setBranchId(locations.check(form.branchId()));
        if(form.source()!=null && !form.source().isBlank() && !"Member invite".equalsIgnoreCase(form.source().trim()))
            lead.setSource(form.source().trim());
        if (form.invite()!=null && !form.invite().isBlank()) {
            users.findByInviteCode(form.invite()).filter(m->m.getRole()==Role.MEMBER &&
                    m.canAttend(LocalDate.now(clock)) && !m.getPhone().equals(form.phone())).ifPresent(referrer->{
                lead.setSource("Member invite");
                lead.setReferrerId(referrer.getId());
                lead.setRewardDays(rules.policy().getReferralDays());
            });
        }
        lead.setPreference(form.preference());
        lead.setFollowUp(LocalDate.now(clock));
        lead.setName(form.name().trim());
        lead.setPhone(form.phone());
        lead.setGoal(form.goal());
        lead.setStatus("NEW");
        lead.setCreatedOn(LocalDate.now(clock));
        leads.save(lead);
    }

    @GetMapping("/leads")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Lead> leads() {
        return leads.findAllByOrderByIdDesc();
    }

    @PutMapping("/leads/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Lead status(@PathVariable Long id, @Valid @RequestBody LeadStatus body) {
        var lead = leads.lockById(id).orElseThrow(() -> notFound());
        if (lead.getMemberId() != null && !"JOINED".equals(body.status())) throw bad("Already enrolled");
        lead.setFollowUp(body.followUp());
        lead.setNotes(body.notes());
        lead.setStatus(body.status());
        return leads.save(lead);
    }

    public record Enrol(Long trainerId, @Valid Intake intake) {}

    @PostMapping("/leads/{id}/enrol")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public PeopleController.Created enrol(@PathVariable Long id, @Valid @RequestBody Enrol form) {
        var lead = leads.lockById(id).orElseThrow(() -> notFound());
        if (lead.getMemberId() != null) throw bad("Already enrolled");
        var created = people.addMember(new PeopleController.Person(lead.getName(), lead.getPhone(),
            form.trainerId(), lead.getGoal(), null, true, lead.getBranchId(),
            form.intake()==null ? Intake.from(lead) : form.intake()));
        lead.setMemberId(created.user().id());
        lead.setStatus("JOINED");
        lead.setFollowUp(null);
        return created;
    }

    @GetMapping("/announcements")
    public List<Announcement> announcements() {
        return announcements.findAllByOrderByIdDesc();
    }

    @PostMapping("/announcements")
    @PreAuthorize("hasRole('ADMIN')")
    public Announcement announce(@Valid @RequestBody Note note) {
        var a = new Announcement();
        a.setTitle(note.title());
        a.setBody(note.body());
        a.setCreatedOn(LocalDate.now(clock));
        return announcements.save(a);
    }

    @DeleteMapping("/announcements/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void remove(@PathVariable Long id) {
        announcements.deleteById(id);
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public Dashboard dashboard() {
        var today = LocalDate.now(clock);
        var members = users.findByRoleOrderByName(Role.MEMBER).stream().filter(User::isActive).toList();
        long scheduled = members.stream().filter(m->m.getValidFrom()!=null && m.getValidFrom().isAfter(today)).count();
        long paused = members.stream().filter(m->m.paused(today)).count();
        long active = members.stream().filter(m -> m.canAttend(today)).count();
        long soon = members.stream().filter(m -> m.canAttend(today)
            && !m.getValidUntil().isAfter(today.plusDays(7))).count();
        var visits = attendance.findByDateBetween(today.minusDays(6), today);
        var week = IntStream.rangeClosed(0, 6).mapToObj(i -> today.minusDays(6 - i))
            .map(d -> new Day(d, visits.stream().filter(v -> v.getDate().equals(d)).count())).toList();
        var allPayments = payments.findByPaidOnBetween(YearMonth.from(today).minusMonths(5).atDay(1),today);
        var allExpenses = expenses.findBySpentOnBetween(YearMonth.from(today).minusMonths(5).atDay(1),today);
        var months = IntStream.rangeClosed(0, 5).mapToObj(i -> YearMonth.from(today).minusMonths(5 - i))
            .map(m -> new Month(m.toString(),
                allPayments.stream().filter(p -> YearMonth.from(p.getPaidOn()).equals(m)).mapToLong(Payment::getAmount).sum(),
                allExpenses.stream().filter(e -> YearMonth.from(e.getSpentOn()).equals(m)).mapToLong(Expense::getAmount).sum()))
            .toList();
        return new Dashboard(active, soon, members.size() - active - paused - scheduled,
            leads.countByStatus("NEW"),
            week.get(6).visits(), week, months, paused, pauses.countByStateAndStartsOnGreaterThanEqual("PENDING",today),leads.awaitingReward());
    }
}

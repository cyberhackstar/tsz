package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/business")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class BusinessController {
    private final UserRepo users;
    private final AttendanceRepo attendance;
    private final LeadRepo leads;
    private final ContactRepo contacts;
    private final BranchRepo branches;
    private final ExpenseRepo expenses;
    private final PaymentRepo payments;
    private final Clock clock;
    private final Access access;

    public record Summary(Branch branch, long collected, long spent, long active, long visits,
                          long expiring, long opportunity, List<Funnel> channels) {}
    public record Funnel(String channel, int enquiries, long enrolled, long paid, long collected) {}
    public record Task(long branchId, String audience, long id, String name, String phone, String reason,
                       LocalDate due, long value, Contact last, boolean whatsApp) {}
    public record Overview(LocalDate today, List<Summary> locations, List<Task> tasks) {}

    @GetMapping
    @Transactional(readOnly=true)
    public Overview overview(@RequestParam(defaultValue="30") int days) {
        if (!List.of(7,30,90).contains(days)) throw bad("Choose 7, 30 or 90 days");
        var today = LocalDate.now(clock);
        var start = today.minusDays(days-1);
        var period = payments.findByPaidOnBetween(start,today);
        var paid = period.stream().filter(p->p.getMemberId()!=null)
            .collect(Collectors.groupingBy(Payment::getMemberId,Collectors.summingLong(Payment::getAmount)));
        var costs = expenses.findBySpentOnBetween(start,today);
        var visits = attendance.findByDateBetween(start,today);
        var latest = payments.latest().stream().filter(p->p.getMemberId()!=null)
            .collect(Collectors.toMap(Payment::getMemberId, Payment::getAmount));
        var lastSeen = attendance.summary(today.minusDays(6)).stream()
            .collect(Collectors.toMap(AttendanceRepo.Summary::getMemberId,AttendanceRepo.Summary::getLatest));
        var last = contacts.latest().stream().collect(Collectors.toMap(c->c.getAudience()+c.getSubjectId(),Function.identity()));
        var prospects = leads.findAllByOrderByIdDesc();
        var members = users.findByRoleOrderByName(Role.MEMBER).stream().filter(User::isActive).toList();
        var dashboard = new ArrayList<Summary>();
        var tasks = new ArrayList<Task>();
        for (var loc : branches.findAllByOrderByIdAsc()) {
            long id = loc.getId();
            var sources = prospects.stream().filter(l->l.getBranchId()==id && l.getCreatedOn()!=null && !l.getCreatedOn().isBefore(start))
                .collect(Collectors.groupingBy(Lead::getSource,TreeMap::new,Collectors.toList()));
            var channels = new ArrayList<Funnel>();
            sources.forEach((name,list)->{
                var converted = list.stream().map(Lead::getMemberId).filter(Objects::nonNull).distinct().toList();
                channels.add(new Funnel(name,list.size(),converted.size(),converted.stream().filter(m->paid.getOrDefault(m,0L)>0).count(),
                    converted.stream().mapToLong(m->paid.getOrDefault(m,0L)).sum()));
            });
            long active=0, expiring=0, opportunity=0;
            for (var m:members) {
                if (m.getBranchId()!=id) continue;
                if(m.paused(today) || (m.getValidFrom()!=null && today.isBefore(m.getValidFrom()))) continue;
                var expiry = m.getValidUntil();
                var seen = lastSeen.getOrDefault(m.getId(),m.getJoinedOn());
                int value = latest.getOrDefault(m.getId(),0);
                var contact = last.get("MEMBER"+m.getId());
                LocalDate due;
                String reason;
                if (expiry==null) {
                    reason="Awaiting payment";
                    due=Objects.requireNonNullElse(m.getJoinedOn(),today);
                } else if (expiry.isBefore(today)) {
                    reason="Expired";
                    due=expiry.plusDays(1);
                } else {
                    active++;
                    if (expiry.isBefore(today.plusDays(30))) {
                        expiring++;
                        opportunity+=value;
                    }
                    if (!expiry.isAfter(today.plusDays(7))) {
                        reason="Renewal due";
                        due=expiry.minusDays(7);
                    } else if (seen!=null && !seen.isAfter(today.minusDays(7))) {
                        reason="Missed a week";
                        due=seen.plusDays(7);
                    } else continue;
                }
                if (contact!=null && !contact.getLoggedAt().toLocalDate().isBefore(due)) due=contact.getFollowUp();
                tasks.add(new Task(id,"MEMBER",m.getId(),m.getName(),m.getPhone(),reason,due,value,contact,m.isReminders()));
            }
            dashboard.add(new Summary(loc,
                period.stream().filter(p->p.getBranchId()==id).mapToLong(Payment::getAmount).sum(),
                costs.stream().filter(e->e.getBranchId()==id).mapToLong(Expense::getAmount).sum(),
                active,visits.stream().filter(v->v.getBranchId()==id).count(),expiring,opportunity,channels));
        }
        for (var l:prospects) {
            if(l.getMemberId()!=null || Set.of("JOINED","CLOSED").contains(l.getStatus())) continue;
            tasks.add(new Task(l.getBranchId(),"LEAD",l.getId(),l.getName(),l.getPhone(),
                "TOUR".equals(l.getStatus()) ? "Club tour" : "Enquiry",
                Objects.requireNonNullElse(l.getFollowUp(),Objects.requireNonNullElse(l.getCreatedOn(),today)),
                0,last.get("LEAD"+l.getId()),true));
        }
        tasks.sort(Comparator.comparing(Task::due).thenComparing(Task::name));
        return new Overview(today,dashboard,tasks);
    }

    public record Outcome(@NotNull @Pattern(regexp="SPOKE|NO_ANSWER|RESCHEDULED") String outcome,
                          @NotNull LocalDate next, @Size(max=250) String note) {}

    @PostMapping("/contacts/{audience}/{id}")
    @Transactional
    public Contact log(@PathVariable String audience,@PathVariable long id,@Valid @RequestBody Outcome form) {
        var today = LocalDate.now(clock);
        if (!form.next().isAfter(today) || form.next().isAfter(today.plusYears(1))) throw bad("Choose a future date within one year");
        if ("LEAD".equals(audience)) {
            var lead=leads.lockById(id).orElseThrow(Access::notFound);
            if(lead.getMemberId()!=null || Set.of("CLOSED","JOINED").contains(lead.getStatus())) throw bad("Enquiry no longer open");
            lead.setFollowUp(form.next());
            if ("NEW".equals(lead.getStatus()) && "SPOKE".equals(form.outcome())) lead.setStatus("CONTACTED");
        } else if ("MEMBER".equals(audience)) {
            users.lockById(id).filter(m->m.isActive() && m.getRole()==Role.MEMBER).orElseThrow(Access::notFound);
        } else throw Access.notFound();
        var c=new Contact();
        c.setAudience(audience);
        c.setSubjectId(id);
        c.setLoggedAt(LocalDateTime.now(clock));
        c.setOperatorId(access.me().getId());
        c.setOutcome(form.outcome());
        c.setNote(form.note());
        c.setFollowUp(form.next());
        return contacts.save(c);
    }

    @GetMapping("/contacts/{audience}/{id}")
    public List<Contact> history(@PathVariable String audience,@PathVariable long id) {
        return contacts.findTop25ByAudienceAndSubjectIdOrderByIdDesc(audience,id);
    }
}

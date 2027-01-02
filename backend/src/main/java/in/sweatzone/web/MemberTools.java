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
import java.util.stream.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class MemberTools {
    private final UserRepo users;
    private final DeliveryRepo deliveries;
    private final AttendanceRepo attendance;
    private final LiftRepo lifts;
    private final PlanRepo plans;
    private final Access access;
    private final Clock clock;
    private final Planner planner;
    private final Messenger messenger;

    public record Preferences(@Min(1) @Max(7) int weeklyGoal,boolean reminders,boolean aiConsent) {}
    public record Routine(Preferences settings,List<Long> visits,int streak,long sets,List<Lift> bests,
                          boolean automation,boolean ai) {}
    public record Dispatch(boolean enabled,List<Delivery> recent) {}

    @GetMapping("/deliveries")
    @PreAuthorize("hasRole('ADMIN')")
    public Dispatch deliveries() {return new Dispatch(messenger.enabled(),deliveries.findTop50ByOrderByIdDesc());}

    @PutMapping("/routine")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void change(@Valid @RequestBody Preferences settings) {
        var m=users.lockById(access.currentId()).orElseThrow();
        m.setWeeklyGoal(settings.weeklyGoal());
        m.setReminders(settings.reminders());
        m.setAiConsent(settings.aiConsent());
    }

    @GetMapping("/routine")
    @PreAuthorize("hasRole('MEMBER')")
    public Routine routine() {
        var m=access.me();
        var today=LocalDate.now(clock);
        var monday=today.with(DayOfWeek.MONDAY);
        var dates=attendance.findByMemberIdOrderByDateDesc(m.getId()).stream().map(Attendance::getDate).toList();
        var weeks=IntStream.rangeClosed(0,7).mapToObj(i->monday.minusWeeks(7-i))
            .map(d->dates.stream().filter(v->!v.isBefore(d) && v.isBefore(d.plusWeeks(1))).count()).toList();
        int streak=0;
        for(int i=weeks.getLast()>=m.getWeeklyGoal()?7:6;i>=0 && weeks.get(i)>=m.getWeeklyGoal();i--) streak++;
        var history=lifts.findByMemberIdOrderByIdDesc(m.getId());
        var best=history.stream().collect(Collectors.toMap(l->l.getExercise().trim().toLowerCase(Locale.ROOT),
            l->l,(a,b)->a.getWeightKg()>=b.getWeightKg()?a:b));
        return new Routine(new Preferences(m.getWeeklyGoal(),m.isReminders(),m.isAiConsent()),weeks,streak,
            history.stream().filter(l->!l.getDate().isBefore(monday)).mapToLong(Lift::getSets).sum(),
            best.values().stream().sorted(Comparator.comparing(Lift::getDate).reversed()).limit(8).toList(),
            messenger.enabled(),planner.enabled());
    }

    public record Suggestion(Plan template,String method,int goal,int visits,int days) {}

    @PostMapping("/members/{id}/suggest")
    @PreAuthorize("hasAnyRole('ADMIN','TRAINER')")
    public Suggestion suggest(@PathVariable long id,@RequestParam PlanType type,@RequestParam(defaultValue="false") boolean ai) {
        var m=access.member(id);
        var options=plans.findByMemberIdIsNullOrderByTitle().stream().filter(p->p.getType()==type && !p.getItems().isEmpty()).limit(80).toList();
        if(options.isEmpty()) throw bad("Create a matching template in Plan library first.");
        var since=LocalDate.now(clock).minusDays(27);
        int visits=(int)attendance.findByMemberIdOrderByDateDesc(id).stream().filter(v->!v.getDate().isBefore(since)).count();
        var words=Arrays.stream(Objects.toString(m.getGoal(),"").toLowerCase(Locale.ROOT).split("[^a-z]+"))
                .filter(w->w.length()>=4).distinct().toList();
        var choices=options.stream().map(p->new Planner.Candidate(
            (int)p.getItems().stream().map(PlanItem::getDay).filter(d->!"Daily".equals(d)).distinct().count(),
            p.getItems().size(),(int)words.stream().filter(w->p.getTitle().toLowerCase(Locale.ROOT).contains(w)).count())).toList();
        var pick=ai && m.isAiConsent() ? planner.choose(new Planner.Input(type.name(),m.getWeeklyGoal(),visits,choices)):OptionalInt.empty();
        int index=pick.orElseGet(()->IntStream.range(0,choices.size()).boxed().min(Comparator.comparingInt(i->{
            var c=choices.get(i);
            return (c.trainingDays()==0?0:Math.abs(c.trainingDays()-m.getWeeklyGoal())) - 2*c.goalOverlap();
        })).orElseThrow());
        var method=pick.isPresent()?"AI match":ai?"Local match · AI disabled, unavailable or permission withheld":"Local match";
        return new Suggestion(options.get(index),method,m.getWeeklyGoal(),visits,choices.get(index).trainingDays());
    }
}

package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import static in.sweatzone.security.Access.notFound;

import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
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
@RequestMapping("/api/workouts")
@RequiredArgsConstructor
public class WorkoutController {
    private final WorkoutRepo workouts;
    private final UserRepo users;
    private final PlanRepo plans;
    private final LiftRepo lifts;
    private final Access access;
    private final Alerts alerts;
    private final Clock clock;

    public record Log(Workout active, WorkoutRepo.Stats stats, List<WorkoutRepo.Row> rows,
                      boolean more, String memberName) {}
    public record Start(@NotNull @Positive Long planId, @NotBlank String day) {}
    public record SetForm(@NotNull Long revision, @NotNull @Min(0) @Digits(integer=3,fraction=0) BigDecimal moveIndex,
                          @Min(1) @Max(200) @Digits(integer=3,fraction=0) BigDecimal reps,
                          @Min(1) @Max(3600) @Digits(integer=4,fraction=0) BigDecimal seconds,
                          @NotNull @Min(0) @Max(600) @Digits(integer=3, fraction=2) BigDecimal weightKg) {}
    public record Revision(@NotNull Long revision) {}
    public record Finish(@NotNull Long revision, @NotNull @Min(1) @Max(10) @Digits(integer=2,fraction=0) BigDecimal effort,
                         @Size(max=500) String reflection) {}
    public record Review(@NotNull Long revision, @NotBlank @Size(max=500) String feedback) {}

    @GetMapping
    @Transactional(readOnly=true)
    public Log list(@RequestParam(defaultValue="false") boolean pending, @RequestParam(defaultValue="0") int page,
                    @RequestParam(required=false) Long memberId) {
        if (page < 0 || page > 1000000) throw bad("Invalid page");
        var me = access.me();
        if (me.getRole() == Role.MEMBER) {
            if (memberId != null && !memberId.equals(me.getId())) throw notFound();
            memberId = me.getId();
        }
        var memberName = memberId == null ? null : access.member(memberId).getName();
        long member = memberId == null ? 0 : memberId;
        long coach = me.getRole() == Role.TRAINER ? me.getId() : 0;
        var rows = workouts.history(member, coach, pending, PageRequest.of(page, 12));
        var stats = workouts.stats(member, coach, LocalDate.now(clock).minusDays(29).atStartOfDay());
        var active = me.getRole() == Role.MEMBER
            ? workouts.findByMemberIdAndFinishedAtIsNull(member).map(this::detail).orElse(null) : null;
        return new Log(active, stats, rows.getContent(), rows.hasNext(), memberName);
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('TRAINER','ADMIN')")
    @Transactional(readOnly=true)
    public WorkoutRepo.Stats summary() {
        var me = access.me();
        return workouts.stats(0, me.getRole() == Role.TRAINER ? me.getId() : 0L,
            LocalDate.now(clock).minusDays(29).atStartOfDay());
    }

    @GetMapping("/{id}")
    @Transactional(readOnly=true)
    public Workout view(@PathVariable Long id) {
        var run = workouts.findById(id).orElseThrow(Access::notFound);
        access.member(run.getMemberId());
        if (run.getFinishedAt() == null && !access.currentId().equals(run.getMemberId())) throw notFound();
        return detail(run);
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public Workout start(@Valid @RequestBody Start form) {
        var member = users.lockById(access.currentId()).orElseThrow(Access::notFound);
        if (workouts.findByMemberIdAndFinishedAtIsNull(member.getId()).isPresent())
            throw conflict("Resume or discard your current workout first.");
        var plan = plans.forWorkout(form.planId())
            .filter(p -> p.getType() == PlanType.WORKOUT && member.getId().equals(p.getMemberId()))
            .orElseThrow(Access::notFound);
        if (plan.getItems().stream().noneMatch(i -> form.day().equals(i.getDay())))
            throw bad("Choose a day from your plan.");
        var run = new Workout();
        run.setMemberId(member.getId());
        run.setPlanId(plan.getId());
        run.setTitle(plan.getTitle());
        run.setTrainingDay(form.day());
        run.setStartedAt(now());
        for (var i : plan.getItems()) {
            if (!form.day().equals(i.getDay()) && !"Daily".equals(i.getDay())) continue;
            int target = i.getSets() == null ? 1 : Math.max(1, i.getSets());
            run.getMoves().add(new Workout.Move(i.getName(), i.getNote(), target, i.getReps(),
                Objects.requireNonNullElse(i.getRestSec(), 0)));
            run.setTargetSets(run.getTargetSets()+target);
        }
        return workouts.saveAndFlush(run);
    }

    @PutMapping("/{id}/sets")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public Workout log(@PathVariable Long id, @RequestBody @Valid SetForm form) {
        var run = draft(id, form.revision());
        if ((form.reps() == null) == (form.seconds() == null)) throw bad("Enter either reps or seconds.");
        int i = form.moveIndex().intValueExact();
        if (i >= run.getMoves().size()) throw bad("Choose an exercise in this session.");
        var count = run.getSets().stream().filter(s -> s.getMoveIndex() == i).count();
        if (count >= run.getMoves().get(i).getTarget()) throw bad("All planned sets are logged for this exercise.");
        var set = new Workout.LoggedSet(i,
            form.reps() == null ? null : form.reps().intValueExact(),
            form.seconds() == null ? null : form.seconds().intValueExact(), form.weightKg(), now());
        run.getSets().add(set);
        return update(run, set.volume());
    }

    @PutMapping("/{id}/undo")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public Workout undo(@PathVariable Long id, @RequestBody @Valid Revision form) {
        var run = draft(id, form.revision());
        if (run.getSets().isEmpty()) throw bad("There is no set to undo.");
        return update(run, run.getSets().removeLast().volume().negate());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public void discard(@PathVariable Long id, @RequestParam long revision) {
        workouts.delete(draft(id, revision));
    }

    @PutMapping("/{id}/finish")
    @PreAuthorize("hasRole('MEMBER')")
    @Transactional
    public Workout finish(@PathVariable Long id, @RequestBody @Valid Finish form) {
        var run = draft(id, form.revision());
        var member = users.lockById(access.currentId()).orElseThrow(Access::notFound);
        if (run.getSets().isEmpty()) throw bad("Log at least one set before finishing.");
        run.setFinishedAt(now());
        run.setEffort(form.effort().intValueExact());
        run.setReflection(form.reflection() == null ? null : form.reflection().strip());
        // Only completed rep sets enter the lift ledger. No check-in or paid session is created.
        for (var set : run.getSets()) {
            if (set.getReps() == null) continue;
            var lift = new Lift();
            lift.setMemberId(member.getId());
            lift.setDate(set.getLoggedAt().toLocalDate());
            lift.setExercise(run.getMoves().get(set.getMoveIndex()).getExercise());
            lift.setSets(1);
            lift.setReps(set.getReps());
            lift.setWeightKg(set.getWeightKg().doubleValue());
            lifts.save(lift);
        }
        if (member.getTrainerId() != null)
            alerts.send(member.getTrainerId(), "Workout ready for review",
                "Open Workout reviews to see the latest sessions from your members.", "workouts");
        return update(run, BigDecimal.ZERO);
    }

    @PutMapping("/{id}/review")
    @PreAuthorize("hasAnyRole('TRAINER','ADMIN')")
    @Transactional
    public Workout review(@PathVariable Long id, @RequestBody @Valid Review form) {
        var run = workouts.lockById(id).orElseThrow(Access::notFound);
        if (run.getFinishedAt() == null) throw notFound();
        users.lockById(run.getMemberId()).orElseThrow(Access::notFound);
        access.member(run.getMemberId());
        if (run.getReviewedAt() != null || run.getRevision() != form.revision())
            throw conflict("This workout has already changed. Open it again.");
        var author = access.me();
        run.setFeedback(form.feedback().strip());
        run.setReviewer(author.getName());
        run.setReviewerId(author.getId());
        run.setReviewedAt(now());
        alerts.send(run.getMemberId(), "Your workout has feedback",
            "Read the coaching note in your workout history.", "workouts");
        return update(run, BigDecimal.ZERO);
    }

    private Workout draft(long id, long revision) {
        var run = workouts.lockById(id).filter(w -> w.getMemberId().equals(access.currentId()))
            .orElseThrow(Access::notFound);
        if (run.getFinishedAt() != null || run.getRevision() != revision)
            throw conflict("This session changed. Refresh before logging another set.");
        return run;
    }

    private Workout update(Workout run, BigDecimal change) {
        run.setSetCount(run.getSets().size());
        run.setVolumeKg(run.getVolumeKg().add(change));
        workouts.flush();
        return detail(run);
    }

    private Workout detail(Workout run) {
        // Load collections while still in the transaction. Lists use the summary projection only.
        run.getMoves().size();
        run.getSets().size();
        return run;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock).withNano(0); }
    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}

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

/** Attendance, body measurements and lifts for one member. */
@RestController
@RequestMapping("/api/members/{id}")
@RequiredArgsConstructor
public class ActivityController {
    private final AttendanceRepo attendance;
    private final ProgressRepo progress;
    private final LiftRepo lifts;
    private final Access access;
    private final Clock clock;

    public record Measure(@Min(20) @Max(300) Double weightKg, @Min(30) @Max(250) Double chestCm,
            @Min(30) @Max(250) Double waistCm, @Min(10) @Max(100) Double armCm, @Size(max = 250) String note) {}
    public record NewLift(@NotBlank String exercise, @Min(1) @Max(30) int sets, @Min(1) @Max(200) int reps,
            @Min(0) @Max(600) double weightKg) {}

    @GetMapping("/attendance")
    public List<Attendance> attendance(@PathVariable Long id) {
        access.member(id);
        return attendance.findByMemberIdOrderByDateDesc(id);
    }

    @PostMapping("/attendance")
    public Attendance checkIn(@PathVariable Long id) {
        var member = access.member(id);
        var today = LocalDate.now(clock);
        if (member.getValidUntil() == null || member.getValidUntil().isBefore(today)) {
            throw bad("Membership is not active. Renew at the front desk.");
        }
        if (attendance.existsByMemberIdAndDate(id, today)) {
            throw bad("Already checked in today");
        }
        var visit = new Attendance();
        visit.setMemberId(id);
        visit.setDate(today);
        visit.setTime(LocalTime.now(clock).withSecond(0).withNano(0));
        return attendance.save(visit);
    }

    @GetMapping("/progress")
    public List<Progress> progress(@PathVariable Long id) {
        access.member(id);
        return progress.findByMemberIdOrderByDateAscIdAsc(id);
    }

    @PostMapping("/progress")
    public Progress addProgress(@PathVariable Long id, @Valid @RequestBody Measure body) {
        access.member(id);
        var p = new Progress();
        p.setMemberId(id);
        p.setDate(LocalDate.now(clock));
        p.setWeightKg(body.weightKg());
        p.setChestCm(body.chestCm());
        p.setWaistCm(body.waistCm());
        p.setArmCm(body.armCm());
        p.setNote(body.note());
        return progress.save(p);
    }

    @GetMapping("/lifts")
    public List<Lift> lifts(@PathVariable Long id) {
        access.member(id);
        return lifts.findByMemberIdOrderByIdDesc(id);
    }

    @PostMapping("/lifts")
    public Lift addLift(@PathVariable Long id, @Valid @RequestBody NewLift body) {
        access.member(id);
        var lift = new Lift();
        lift.setMemberId(id);
        lift.setDate(LocalDate.now(clock));
        lift.setExercise(body.exercise());
        lift.setSets(body.sets());
        lift.setReps(body.reps());
        lift.setWeightKg(body.weightKg());
        return lifts.save(lift);
    }
}

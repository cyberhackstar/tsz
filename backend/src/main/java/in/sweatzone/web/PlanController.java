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

/** Workout and diet plans. A plan without a member is a reusable template. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PlanController {
    private final PlanRepo plans;
    private final Access access;
    private final Clock clock;

    public record PlanForm(@NotNull PlanType type, Long memberId, @NotBlank String title,
            @Size(max = 1000) String notes, @NotNull @Size(min = 1, max = 200) List<@NotNull @Valid PlanItem> items) {}

    @GetMapping("/members/{id}/plans")
    public List<Plan> forMember(@PathVariable Long id) {
        access.member(id);
        return plans.findByMemberIdOrderByIdDesc(id);
    }

    @GetMapping("/templates")
    @PreAuthorize("hasAnyRole('ADMIN','TRAINER')")
    public List<Plan> templates() {
        return plans.findByMemberIdIsNullOrderByTitle();
    }

    @PostMapping("/plans")
    @PreAuthorize("hasAnyRole('ADMIN','TRAINER')")
    @Transactional
    public Plan create(@Valid @RequestBody PlanForm form) {
        if (form.memberId() != null) {
            access.member(form.memberId());
        }
        var plan = new Plan();
        plan.setMemberId(form.memberId());
        plan.setType(form.type());
        plan.setAuthorId(access.me().getId());
        return save(plan, form);
    }

    @PutMapping("/plans/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TRAINER')")
    @Transactional
    public Plan update(@PathVariable Long id, @Valid @RequestBody PlanForm form) {
        return save(writable(id), form);
    }

    @DeleteMapping("/plans/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TRAINER')")
    @Transactional
    public void delete(@PathVariable Long id) {
        plans.delete(writable(id));
    }

    private Plan writable(Long id) {
        var plan = plans.findById(id).orElseThrow(() -> notFound());
        var me = access.me();
        if (plan.getMemberId() != null) {
            access.member(plan.getMemberId());
        } else if (me.getRole() != Role.ADMIN && !me.getId().equals(plan.getAuthorId())) {
            throw bad("Only the author or the owner can change this template");
        }
        return plan;
    }

    private Plan save(Plan plan, PlanForm form) {
        plan.setTitle(form.title().trim());
        plan.setNotes(form.notes());
        plan.setUpdatedOn(LocalDate.now(clock));
        plan.getItems().clear();
        plan.getItems().addAll(form.items());
        return plans.save(plan);
    }
}

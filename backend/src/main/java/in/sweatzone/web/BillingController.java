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

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BillingController {
    private final MembershipRepo memberships;
    private final PaymentRepo payments;
    private final ExpenseRepo expenses;
    private final PayRunRepo runs;
    private final UserRepo users;
    private final Access access;
    private final in.sweatzone.billing.PaymentLedger ledger;
    private final Clock clock;
    private final Locations locations;

    public record MembershipForm(@NotBlank @Size(max=65) String name, @Min(1) @Max(36) int months, @Min(0) int price, boolean active) {}
    public record PaymentForm(@NotNull Long membershipId, @NotBlank @Pattern(regexp = "UPI|Cash|Card") String mode, @NotNull UUID requestId) {}
    public record RefundForm(@NotBlank @Size(max=200) String reason) {}
    public record ExpenseForm(@NotBlank @Size(max=160) String title, @Min(1) int amount, Long branchId) {}

    @GetMapping("/memberships")
    public List<Membership> memberships() {
        return memberships.findAll();
    }

    @PostMapping("/memberships")
    @PreAuthorize("hasRole('ADMIN')")
    public Membership addMembership(@Valid @RequestBody MembershipForm form) {
        return save(new Membership(), form);
    }

    @PutMapping("/memberships/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Membership editMembership(@PathVariable Long id, @Valid @RequestBody MembershipForm form) {
        return save(memberships.findById(id).orElseThrow(() -> notFound()), form);
    }

    private Membership save(Membership m, MembershipForm form) {
        m.setName(form.name());
        m.setMonths(form.months());
        m.setPrice(form.price());
        m.setActive(form.active());
        return memberships.save(m);
    }

    @GetMapping("/payments")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Payment> payments() {
        return payments.findAllByOrderByIdDesc();
    }

    @GetMapping("/members/{id}/payments")
    @PreAuthorize("hasAnyRole('ADMIN','MEMBER')")
    public List<Payment> memberPayments(@PathVariable Long id) {
        access.member(id);
        return payments.findByMemberIdOrderByIdDesc(id);
    }

    @PostMapping("/members/{id}/payments")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Payment pay(@PathVariable Long id, @Valid @RequestBody PaymentForm form) {
        var member = users.lockById(id).filter(u -> u.getRole() == Role.MEMBER).orElseThrow(() -> notFound());
        var plan = memberships.findById(form.membershipId()).filter(Membership::isActive)
            .orElseThrow(() -> bad("Choose an active membership"));
        return ledger.record(member,plan.getId(),plan.getName(),plan.getMonths(),plan.getPrice(),
            form.mode(),"desk_" + form.requestId());
    }

    @PostMapping("/payments/{id}/refund")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Payment refund(@PathVariable long id, @Valid @RequestBody RefundForm form) {
        var memberId = payments.memberOf(id).orElseThrow(() -> notFound());
        // Lock before reading the receipt, so two refunds cannot both see it as unpaid.
        var member = users.lockById(memberId).orElseThrow(() -> notFound());
        return ledger.refund(member, payments.findById(id).orElseThrow(() -> notFound()), form.reason().trim());
    }

    @GetMapping("/expenses")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Expense> expenses() {
        return expenses.findAllByOrderBySpentOnDesc();
    }

    @PostMapping("/expenses")
    @PreAuthorize("hasRole('ADMIN')")
    public Expense addExpense(@Valid @RequestBody ExpenseForm form) {
        var e = new Expense();
        e.setTitle(form.title());
        e.setBranchId(locations.check(form.branchId()));
        e.setAmount(form.amount());
        e.setSpentOn(LocalDate.now(clock));
        return expenses.save(e);
    }

    @DeleteMapping("/expenses/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteExpense(@PathVariable Long id) {
        if (runs.existsByExpenseId(id)) throw bad("Payroll entries are locked");
        expenses.deleteById(id);
    }
}

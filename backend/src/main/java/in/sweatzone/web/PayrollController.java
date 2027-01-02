package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payroll")
@RequiredArgsConstructor
public class PayrollController {
    private final PayRunRepo runs;
    private final ExpenseRepo expenses;
    private final UserRepo users;
    private final PaymentRepo payments;
    private final Access access;
    private final Clock clock;

    public record Statement(long id, String name, long sales, PayRun paid, int commissionRate) {}
    public record Approval(@NotNull YearMonth period, @Min(0) @Max(10000000) int basePay,
                          @Min(0) @Max(100) int rate, @NotNull @PositiveOrZero Long expectedSales) {}

    @GetMapping("/mine")
    @PreAuthorize("hasRole('TRAINER')")
    public List<PayRun> mine() {
        return runs.findByTrainerIdOrderByPeriodDesc(access.me().getId());
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<Statement> preview(@RequestParam YearMonth period) {
        check(period);
        var sales = payments.findByPaidOnBetween(period.atDay(1),period.atEndOfMonth()).stream()
            .filter(p -> p.getCoachId()!=null)
            .collect(Collectors.groupingBy(Payment::getCoachId, Collectors.summingLong(Payment::getAmount)));
        var paid = runs.findByPeriod(period.toString()).stream().collect(Collectors.toMap(PayRun::getTrainerId,p->p));
        return users.findByRoleOrderByName(Role.TRAINER).stream().map(t ->
            new Statement(t.getId(),t.getName(),Math.max(0L,sales.getOrDefault(t.getId(),0L)),paid.get(t.getId()), t.getCommissionRate())).toList();
    }

    private void check(YearMonth period) {
        if (!period.isBefore(YearMonth.now(clock)) || period.getYear()<2000) throw bad("Choose a completed month");
    }

    @PostMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public PayRun record(@PathVariable long id, @Valid @RequestBody Approval form) {
        check(form.period());
        var trainer = users.lockById(id).filter(u->u.getRole()==Role.TRAINER).orElseThrow(Access::notFound);
        var month = form.period().toString();
        if (runs.existsByTrainerIdAndPeriod(id,month)) throw bad("This month is already posted");
        long sales = Math.max(0L,payments.sales(id,form.period().atDay(1),form.period().atEndOfMonth()));
        if (sales!=form.expectedSales()) throw bad("Collections changed. Reload the preview.");
        long fee = Math.round(sales * (form.rate() / 100.0));
        long total = form.basePay()+fee;
        if (total<=0 || total>Integer.MAX_VALUE) throw bad("Check the payout amount");
        var expense = new Expense();
        var today = LocalDate.now(clock);
        expense.setTitle("Trainer pay · "+trainer.getName()+" · "+month);
        expense.setAmount((int)total);
        expense.setBranchId(trainer.getBranchId());
        expense.setSpentOn(today);
        var run = new PayRun();
        run.setExpenseId(expenses.save(expense).getId());
        run.setTrainerId(id);
        run.setRecordedOn(today);
        run.setPeriod(month);
        run.setBasePay(form.basePay());
        run.setCommission((int)fee);
        run.setRate(form.rate());
        run.setSales(sales);
        return runs.save(run);
    }
}

package in.sweatzone.repo;

import in.sweatzone.domain.PayRun;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface PayRunRepo extends JpaRepository<PayRun, Long> {
    List<PayRun> findByPeriod(String period);
    List<PayRun> findByTrainerIdOrderByPeriodDesc(long trainerId);
    boolean existsByExpenseId(long expenseId);
    boolean existsByTrainerIdAndPeriod(long trainerId,String period);
}

package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface ExpenseRepo extends JpaRepository<Expense, Long> {
    List<Expense> findAllByOrderBySpentOnDesc();
    List<Expense> findBySpentOnBetween(LocalDate start, LocalDate end);
}

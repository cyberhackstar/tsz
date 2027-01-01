package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface PlanRepo extends JpaRepository<Plan, Long> {
    List<Plan> findByMemberIdOrderByIdDesc(Long memberId);
    List<Plan> findByMemberIdIsNullOrderByTitle();
}

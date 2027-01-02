package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface ProgressRepo extends JpaRepository<Progress, Long> {
    List<Progress> findByMemberIdOrderByDateAscIdAsc(Long memberId);
    List<Progress> findByMemberIdInOrderByDateAscIdAsc(Collection<Long> members);
}

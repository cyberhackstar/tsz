package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface LiftRepo extends JpaRepository<Lift, Long> {
    List<Lift> findByMemberIdOrderByIdDesc(Long memberId);
    List<Lift> findByMemberIdIn(Collection<Long> members);
}

package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface MembershipRepo extends JpaRepository<Membership, Long> {
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select m from Membership m where m.id=?1")
    Optional<Membership> lockById(Long id);

}

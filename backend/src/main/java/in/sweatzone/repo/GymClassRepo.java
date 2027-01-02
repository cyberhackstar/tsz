package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface GymClassRepo extends JpaRepository<GymClass, Long> {
    List<GymClass> findByRetiredFalse();
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from GymClass c where c.id = ?1")
    Optional<GymClass> lockById(Long id);
}

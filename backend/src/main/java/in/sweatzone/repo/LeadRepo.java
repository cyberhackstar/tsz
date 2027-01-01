package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface LeadRepo extends JpaRepository<Lead, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Lead l where l.id = ?1")
    Optional<Lead> lockById(Long id);
    List<Lead> findAllByOrderByIdDesc();
    long countByStatus(String status);
    List<Lead> findByCreatedOnBetween(LocalDate from, LocalDate to);
}

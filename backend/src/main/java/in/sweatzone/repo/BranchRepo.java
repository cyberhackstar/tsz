package in.sweatzone.repo;

import in.sweatzone.domain.Branch;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface BranchRepo extends JpaRepository<Branch, Long> {
    List<Branch> findAllByOrderByIdAsc();
    boolean existsByNameIgnoreCase(String name);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Branch b where b.id = ?1")
    Optional<Branch> lockById(Long id);
    Optional<Branch> findByDeviceHash(String hash);
}

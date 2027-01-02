package in.sweatzone.repo;

import in.sweatzone.domain.AccessDevice;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface AccessDeviceRepo extends JpaRepository<AccessDevice, Long> {
    Optional<AccessDevice> findByKeyHash(String hash);
    List<AccessDevice> findAllByOrderByIdAsc();
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from AccessDevice d where d.keyHash=?1")
    Optional<AccessDevice> lockByKeyHash(String hash);
}

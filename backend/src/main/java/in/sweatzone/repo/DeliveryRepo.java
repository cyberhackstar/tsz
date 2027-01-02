package in.sweatzone.repo;

import in.sweatzone.domain.Delivery;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface DeliveryRepo extends JpaRepository<Delivery, Long> {
    boolean existsByMemberIdAndExpiry(long memberId,LocalDate expiry);
    List<Delivery> findTop50ByOrderByIdDesc();
}

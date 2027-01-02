package in.sweatzone.repo;

import in.sweatzone.domain.PushSubscription;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface PushSubscriptionRepo extends JpaRepository<PushSubscription, Long> {
    Optional<PushSubscription> findByEndpoint(String endpoint);
    List<PushSubscription> findByUserIdOrderByIdDesc(long user);
}

package in.sweatzone.repo;

import in.sweatzone.domain.AuditEvent;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface AuditEventRepo extends JpaRepository<AuditEvent, Long> {
    List<AuditEvent> findTop100ByOrderByIdDesc();
    List<AuditEvent> findTop100ByActorIdOrderByIdDesc(Long actorId);
}

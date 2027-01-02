package in.sweatzone.repo;

import in.sweatzone.domain.DeviceEvent;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface DeviceEventRepo extends JpaRepository<DeviceEvent, Long> {
    Optional<DeviceEvent> findByDeviceIdAndEventId(long device,String eventId);
    List<DeviceEvent> findTop50ByOrderByIdDesc();
}

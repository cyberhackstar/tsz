package in.sweatzone.repo;

import in.sweatzone.domain.DeviceEnrolment;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface DeviceEnrolmentRepo extends JpaRepository<DeviceEnrolment, Long> {
    Optional<DeviceEnrolment> findByDeviceIdAndExternalId(long device,String externalId);
    boolean existsByDeviceIdAndExternalId(long device,String externalId);
    boolean existsByDeviceIdAndMemberId(long device,long member);
    List<DeviceEnrolment> findAllByOrderByIdDesc();
    void deleteByDeviceId(long device);
}

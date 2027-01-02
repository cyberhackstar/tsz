package in.sweatzone.repo;

import in.sweatzone.domain.Appointment;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface AppointmentRepo extends JpaRepository<Appointment, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Appointment a where a.id=?1")
    Optional<Appointment> lockById(Long id);
    List<Appointment> findByStartsAtGreaterThanEqualOrderByStartsAt(LocalDateTime since);
    List<Appointment> findByTrainerIdAndStartsAtGreaterThanEqual(long trainer,LocalDateTime since);
    List<Appointment> findByMemberIdAndStartsAtBetween(long member,LocalDateTime begin,LocalDateTime end);
    boolean existsByMemberIdAndStartsAtGreaterThanEqual(long memberId,LocalDateTime start);
}

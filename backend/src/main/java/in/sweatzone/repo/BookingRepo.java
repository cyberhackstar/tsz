package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface BookingRepo extends JpaRepository<Booking, Long> {
    List<Booking> findByDate(LocalDate date);
    List<Booking> findByClassIdAndDate(Long classId, LocalDate date);
    Optional<Booking> findByClassIdAndMemberIdAndDate(Long classId, Long memberId, LocalDate date);
    long countByClassIdAndDate(Long classId, LocalDate date);
    void deleteByClassId(Long classId);
}

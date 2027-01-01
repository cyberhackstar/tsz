package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface AttendanceRepo extends JpaRepository<Attendance, Long> {
    List<Attendance> findByMemberIdOrderByDateDesc(Long memberId);
    List<Attendance> findByDateBetween(LocalDate from, LocalDate to);
    boolean existsByMemberIdAndDate(Long memberId, LocalDate date);
}

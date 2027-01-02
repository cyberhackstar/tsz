package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface AttendanceRepo extends JpaRepository<Attendance, Long> {
    interface Summary {
        Long getMemberId();
        LocalDate getLatest();
        long getVisits();
    }
    @Query("select a.memberId as memberId, max(a.date) as latest, sum(case when a.date >= ?1 then 1 else 0 end) as visits from Attendance a group by a.memberId")
    List<Summary> summary(LocalDate since);
    List<Attendance> findByMemberIdOrderByDateDesc(Long memberId);
    List<Attendance> findByDateBetween(LocalDate from, LocalDate to);
    boolean existsByMemberIdAndDate(Long memberId, LocalDate date);
}

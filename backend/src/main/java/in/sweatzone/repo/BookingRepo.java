package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface BookingRepo extends JpaRepository<Booking, Long> {
    List<Booking> findByDateBetweenOrderByIdAsc(LocalDate from, LocalDate to);
    @Query("select count(b) from Booking b join User u on u.id=b.memberId where b.classId=?1 and b.date=?2 and u.active=true and u.validUntil>=?2 and (u.pauseFrom is null or ?2 < u.pauseFrom or ?2 > u.pauseThrough)")
    long eligibleCount(Long classId, LocalDate date);
    List<Booking> findByClassIdAndDate(Long classId, LocalDate date);
    Optional<Booking> findByClassIdAndMemberIdAndDate(Long classId, Long memberId, LocalDate date);
    long countByClassIdAndDate(Long classId, LocalDate date);
    void deleteByClassId(Long classId);
    boolean existsByMemberIdAndDateBetween(long memberId,LocalDate from,LocalDate to);
    boolean existsByMemberIdAndDateAfter(long memberId, LocalDate date);
}

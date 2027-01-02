package in.sweatzone.repo;

import in.sweatzone.domain.Booking;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface BookingRepo extends JpaRepository<Booking, Long> {
    List<Booking> findByDateBetweenOrderByIdAsc(LocalDate from, LocalDate to);
    List<Booking> findByMemberIdAndDateBetween(long member, LocalDate from, LocalDate to);
    List<Booking> findByClassIdAndMemberIdAndDateGreaterThanEqual(long id,long member,LocalDate from);
    List<Booking> findByClassIdAndDateOrderByIdAsc(Long classId, LocalDate date);
    Optional<Booking> findByClassIdAndMemberIdAndDate(Long classId, Long memberId, LocalDate date);
    Optional<Booking> findFirstByClassIdAndDateAndWaitlistedTrueOrderByIdAsc(Long classId, LocalDate date);
    long countByClassIdAndDateAndWaitlistedFalse(Long classId, LocalDate date);
    boolean existsByMemberIdAndDateBetween(long memberId,LocalDate from,LocalDate to);
    boolean existsByMemberIdAndDateAfter(long memberId, LocalDate date);

    @Query("select b from Booking b join GymClass c on b.classId=c.id where b.date between ?1 and ?2 "
        +"and b.waitlisted=false and (?3=true or c.trainerId=?4 or b.memberId=?5) order by b.date desc,c.startTime desc,c.id,b.id")
    List<Booking> roll(LocalDate from,LocalDate to,boolean owner,long trainer,long member);

    @Query("select c.id from GymClass c join Booking b on b.classId=c.id where b.memberId=?1 and b.date>=?2 order by c.id")
    List<Long> classesFrom(long member,LocalDate from);
}

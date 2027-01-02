package in.sweatzone.repo;

import in.sweatzone.domain.MembershipPause;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface MembershipPauseRepo extends JpaRepository<MembershipPause,Long> {
    List<MembershipPause> findByMemberIdOrderByIdDesc(long memberId);
    List<MembershipPause> findAllByOrderByIdDesc();
    boolean existsByMemberIdAndStateAndStartsOnGreaterThanEqual(long memberId,String state,LocalDate from);
    long countByStateAndStartsOnGreaterThanEqual(String state,LocalDate day);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from MembershipPause p where p.id=?1")
    Optional<MembershipPause> lockById(long id);
}

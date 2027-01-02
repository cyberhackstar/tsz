package in.sweatzone.repo;

import in.sweatzone.domain.RenewalNotice;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface RenewalNoticeRepo extends JpaRepository<RenewalNotice,Long> {
    List<RenewalNotice> findFirst50ByOrderByIdDesc();
    List<RenewalNotice> findTop10ByStatusOrderById(String status);
    boolean existsByMemberIdAndExpiryAndRequestedOnAndChannel(Long memberId,LocalDate expiry,LocalDate day,String channel);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from RenewalNotice n where n.id=?1")
    Optional<RenewalNotice> lockById(Long id);
}

package in.sweatzone.repo;

import in.sweatzone.domain.ClubAlert;
import java.util.List;
import org.springframework.data.jpa.repository.*;

public interface ClubAlertRepo extends JpaRepository<ClubAlert,Long> {
    List<ClubAlert> findTop40ByRecipientOrderByIdDesc(long recipient);

    @Modifying(clearAutomatically=true,flushAutomatically=true)
    @Query("update ClubAlert a set a.seen=true where a.recipient=?1 and a.id in ?2 and a.seen=false")
    void markSeen(long recipient, List<Long> ids);
}

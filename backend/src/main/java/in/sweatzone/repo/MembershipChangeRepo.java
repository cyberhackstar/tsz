package in.sweatzone.repo;

import in.sweatzone.domain.MembershipChange;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;

public interface MembershipChangeRepo extends JpaRepository<MembershipChange,Long> {
    java.util.Optional<MembershipChange> findFirstByTargetIdOrderByIdDesc(Long targetId);

    @Query("select e from MembershipChange e where (:target=0 or e.targetId=:target) order by e.id desc")
    Slice<MembershipChange> history(long target, Pageable page);
}

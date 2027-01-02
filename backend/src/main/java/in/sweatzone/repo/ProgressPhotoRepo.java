package in.sweatzone.repo;

import in.sweatzone.domain.ProgressPhoto;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface ProgressPhotoRepo extends JpaRepository<ProgressPhoto, Long> {
    interface Meta { Long getId(); LocalDate getTakenOn(); String getPose(); }
    @Query("select p.id as id, p.takenOn as takenOn, p.pose as pose from ProgressPhoto p where p.memberId=?1 order by p.takenOn desc, p.id desc")
    List<Meta> meta(long member);
    Optional<ProgressPhoto> findByIdAndMemberId(long id,long member);
    long countByMemberId(long member);
}

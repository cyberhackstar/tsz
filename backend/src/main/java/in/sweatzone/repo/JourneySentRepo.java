package in.sweatzone.repo;

import in.sweatzone.domain.JourneySent;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface JourneySentRepo extends JpaRepository<JourneySent, Long> {
    boolean existsByMemberIdAndTypeAndReference(long member,String type,String reference);
    List<JourneySent> findTop50ByOrderByIdDesc();
}

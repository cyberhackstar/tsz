package in.sweatzone.repo;

import in.sweatzone.domain.Renewal;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RenewalRepo extends JpaRepository<Renewal, String> {
    @org.springframework.data.jpa.repository.Query("select r.memberId from Renewal r where r.reference=?1")
    Optional<Long> memberForReference(String ref);
    Optional<Renewal> findFirstByMemberIdAndStatusOrderByCreatedAtDesc(Long memberId, String status);
}

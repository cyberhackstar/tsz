package in.sweatzone.repo;

import in.sweatzone.domain.GatePass;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GatePassRepo extends JpaRepository<GatePass, Long> {
    @org.springframework.data.jpa.repository.Query("select p.memberId from GatePass p where p.code=?1")
    Optional<Long> memberForCode(String code);
    Optional<GatePass> findByCode(String code);
}

package in.sweatzone.repo;

import in.sweatzone.domain.BenefitRules;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;

public interface BenefitRulesRepo extends JpaRepository<BenefitRules,Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from BenefitRules r where r.id=1")
    BenefitRules lockRules();

    default BenefitRules policy() {return findById(1L).orElseThrow();}
}

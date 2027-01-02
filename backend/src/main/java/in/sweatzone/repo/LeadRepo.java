package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface LeadRepo extends JpaRepository<Lead, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Lead l where l.id = ?1")
    Optional<Lead> lockById(Long id);
    List<Lead> findAllByOrderByIdDesc();
    long countByStatus(String status);
    @Query("""
        select count(l) from Lead l where l.referrerId is not null
          and l.rewardedOn is null and l.rewardDays>0
          and exists (select p.id from Payment p where p.memberId=l.memberId and p.training=false and p.refunded=false and p.amount>0)
        """)
    long awaitingReward();
    List<Lead> findByCreatedOnBetween(LocalDate from, LocalDate to);
    List<Lead> findByReferrerIdIsNotNullOrderByIdDesc();
    List<Lead> findByReferrerIdOrderByIdDesc(long id);
}

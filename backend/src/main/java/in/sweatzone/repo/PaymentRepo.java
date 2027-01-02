package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface PaymentRepo extends JpaRepository<Payment, Long> {
    @Query("select p.memberId from Payment p where p.id=?1")
    Optional<Long> memberOf(long id);
    Optional<Payment> findByRequestKey(String requestKey);
    List<Payment> findByMemberIdOrderByIdDesc(Long memberId);
    List<Payment> findAllByOrderByIdDesc();
    List<Payment> findByPaidOnBetween(LocalDate start, LocalDate end);
    @Query("select p from Payment p where p.id in (select max(q.id) from Payment q where q.training=false and q.amount>=0 and q.refunded=false group by q.memberId)")
    List<Payment> latest();
    @Query("select coalesce(sum(p.amount),0) from Payment p where p.coachId=?1 and p.paidOn between ?2 and ?3")
    long sales(long coach,LocalDate from,LocalDate to);
    boolean existsByMemberIdAndTrainingFalseAndRefundedFalseAndAmountGreaterThan(long memberId,int minimum);
    @Query("select distinct p.memberId from Payment p where p.training=false and p.refunded=false and p.amount>0 and p.memberId in ?1")
    Set<Long> paidAccounts(Collection<Long> ids);
    @Query("""
        select p from Payment p where p.id in (
            select min(q.id) from Payment q
            where q.training=false and q.refunded=false and q.amount>0
              and q.memberId in (select l.memberId from Lead l where l.referrerId is not null)
            group by q.memberId)
        """)
    List<Payment> firstReferralReceipts();
}

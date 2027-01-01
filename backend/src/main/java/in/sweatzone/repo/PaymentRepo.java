package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface PaymentRepo extends JpaRepository<Payment, Long> {
    Optional<Payment> findByRequestKey(String requestKey);
    List<Payment> findByMemberIdOrderByIdDesc(Long memberId);
    List<Payment> findAllByOrderByIdDesc();
    List<Payment> findByPaidOnBetween(LocalDate start, LocalDate end);
    @Query("select p from Payment p where p.id in (select max(q.id) from Payment q where q.training=false group by q.memberId)")
    List<Payment> latest();
    @Query("select coalesce(sum(p.amount),0) from Payment p where p.coachId=?1 and p.paidOn between ?2 and ?3")
    long sales(long coach,LocalDate from,LocalDate to);
}

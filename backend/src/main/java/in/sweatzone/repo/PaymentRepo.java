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
}

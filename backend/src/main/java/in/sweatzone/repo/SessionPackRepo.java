package in.sweatzone.repo;

import in.sweatzone.domain.SessionPack;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface SessionPackRepo extends JpaRepository<SessionPack, Long> {
    Optional<SessionPack> findByPaymentId(long paymentId);
    List<SessionPack> findByMemberIdOrderByExpiresOnAscIdAsc(long memberId);
    List<SessionPack> findByMemberIdAndRemainingGreaterThanAndExpiresOnGreaterThanEqualOrderByExpiresOnAscIdAsc(
        long memberId,int balance,LocalDate date);
}

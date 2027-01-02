package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface UserRepo extends JpaRepository<User, Long> {
    Optional<User> findByPhone(String phone);
    boolean existsByRole(Role role);
    List<User> findByRoleOrderByName(Role role);
    List<User> findByRoleAndTrainerIdOrderByName(Role role, Long trainerId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = ?1")
    Optional<User> lockById(Long id);
    Optional<User> findByBadge(String badge);
    List<User> findByActiveTrueAndRemindersTrueAndValidUntil(LocalDate date);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findByInviteCode(String code);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.badge=?1")
    Optional<User> lockByBadge(String badge);
}

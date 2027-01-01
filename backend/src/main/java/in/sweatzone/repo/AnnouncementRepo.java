package in.sweatzone.repo;

import in.sweatzone.domain.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface AnnouncementRepo extends JpaRepository<Announcement, Long> {
    List<Announcement> findAllByOrderByIdDesc();
}

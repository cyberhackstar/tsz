package in.sweatzone.repo;

import in.sweatzone.domain.ClassChange;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassChangeRepo extends JpaRepository<ClassChange,Long> {
    List<ClassChange> findBySessionDateGreaterThanEqualOrderBySessionDateDesc(LocalDate first);
    List<ClassChange> findByClassIdAndSessionDateGreaterThanEqual(long classId, LocalDate first);
    boolean existsByClassIdAndSessionDate(long classId, LocalDate date);
}

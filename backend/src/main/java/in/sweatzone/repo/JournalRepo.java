package in.sweatzone.repo;

import in.sweatzone.domain.JournalEntry;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JournalRepo extends JpaRepository<JournalEntry, Long> {
    List<JournalEntry> findTop100ByMemberIdOrderByIdDesc(Long memberId);
}

package in.sweatzone.repo;

import in.sweatzone.domain.Workout;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;

public interface WorkoutRepo extends JpaRepository<Workout, Long> {
    Optional<Workout> findByMemberIdAndFinishedAtIsNull(long memberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Workout w where w.id = ?1")
    Optional<Workout> lockById(long id);

    interface Row {
        long getId();
        long getMemberId();
        String getMemberName();
        String getTitle();
        String getTrainingDay();
        int getSetCount();
        int getTargetSets();
        BigDecimal getVolumeKg();
        Integer getEffort();
        LocalDateTime getFinishedAt();
        LocalDateTime getReviewedAt();
    }

    interface Stats {
        long getCompleted();
        long getLoggedSets();
        long getPending();
        BigDecimal getVolumeKg();
    }

    // Both totals and rows follow the current trainer assignment. Drafts are private.
    String SCOPE = """
        from Workout w join User m on m.id = w.memberId
        where w.finishedAt is not null and (:member = 0 or w.memberId = :member)
          and (:coach = 0 or m.trainerId = :coach)
        """;
    @Query("""
        select w.id as id, w.memberId as memberId, m.name as memberName, w.title as title,
          w.trainingDay as trainingDay, w.setCount as setCount, w.targetSets as targetSets,
          w.volumeKg as volumeKg, w.effort as effort, w.finishedAt as finishedAt, w.reviewedAt as reviewedAt
        """ + SCOPE + """
          and (:pending = false or w.reviewedAt is null)
        order by case when :pending = true then w.finishedAt end asc, w.finishedAt desc, w.id desc
        """)
    Slice<Row> history(long member, long coach, boolean pending, Pageable page);

    @Query("""
        select count(case when w.finishedAt >= :since then 1 end) as completed,
          coalesce(sum(case when w.finishedAt >= :since then w.setCount else 0 end), 0) as loggedSets,
          coalesce(sum(case when w.finishedAt >= :since then w.volumeKg else 0 end), 0) as volumeKg,
          count(case when w.reviewedAt is null then 1 end) as pending
        """ + SCOPE + " and (w.finishedAt >= :since or w.reviewedAt is null)")
    Stats stats(long member, long coach, LocalDateTime since);
}

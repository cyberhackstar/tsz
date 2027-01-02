package in.sweatzone.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import lombok.*;

/** A snapshot of one day of a plan. Editing a plan never rewrites the member's log. */
@Entity
@Table(name = "workouts")
@Getter @Setter
public class Workout {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Version private long revision;
    private Long memberId;
    private Long planId;
    private String title;
    private String trainingDay;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private int setCount;
    private int targetSets;
    @Column(precision = 14, scale = 2) private BigDecimal volumeKg = BigDecimal.ZERO;
    private Integer effort;
    @Column(length = 500) private String reflection;
    @Column(length = 500) private String feedback;
    @JsonIgnore private Long reviewerId;
    private String reviewer;
    private LocalDateTime reviewedAt;

    @Embeddable @Getter @NoArgsConstructor @AllArgsConstructor
    public static class Move {
        private String exercise;
        private String cue;
        private int target;
        private String prescription;
        private int restSec;
    }

    @Embeddable @Getter @NoArgsConstructor @AllArgsConstructor
    public static class LoggedSet {
        private int moveIndex;
        private Integer reps;
        private Integer seconds;
        @Column(precision = 5, scale = 2) private BigDecimal weightKg;
        private LocalDateTime loggedAt;

        public BigDecimal volume() {
            return reps == null ? BigDecimal.ZERO : weightKg.multiply(BigDecimal.valueOf(reps));
        }
    }

    @ElementCollection
    @CollectionTable(name = "workout_moves", joinColumns = @JoinColumn(name = "workout_id"))
    @OrderColumn(name = "position")
    private List<Move> moves = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "workout_sets", joinColumns = @JoinColumn(name = "workout_id"))
    @OrderColumn(name = "position")
    private List<LoggedSet> sets = new ArrayList<>();
}

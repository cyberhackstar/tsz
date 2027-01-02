package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "bookings", uniqueConstraints = @UniqueConstraint(columnNames = {"classId", "memberId", "date"}))
@Getter
@Setter
public class Booking {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long classId;
    private Long memberId;
    private LocalDate date;
    @Column(nullable=false) private boolean waitlisted;
    @Column(length=10) private String outcome;
    private Long markedBy;
    private LocalDateTime markedAt;
    @Version private long revision;
}

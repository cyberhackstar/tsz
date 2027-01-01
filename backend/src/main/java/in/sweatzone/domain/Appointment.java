package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity
@Table(name="appointments",uniqueConstraints={@UniqueConstraint(columnNames={"trainerId","startsAt"}),@UniqueConstraint(columnNames={"memberId","startsAt"})})
@Getter
@Setter
public class Appointment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version private long revision;
    private long trainerId;
    private long branchId;
    private LocalDateTime startsAt;
    private Long memberId;
    private Long packId;
    @Column(length=12) private String state;
}

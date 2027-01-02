package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.LocalDate;
import lombok.*;

@Entity @Getter @Setter
@Table(name="class_changes",uniqueConstraints=@UniqueConstraint(columnNames={"classId","sessionDate"}))
public class ClassChange {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    private long classId;
    private LocalDate sessionDate;
    @Column(length=160) private String reason;
    private int affected;
    private boolean series;
    private long changedBy;
}

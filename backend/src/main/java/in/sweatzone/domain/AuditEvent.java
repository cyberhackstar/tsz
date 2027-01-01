package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity
@Table(name="audit_events")
@Getter
@Setter
public class AuditEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private LocalDateTime occurredAt;
    private Long actorId;
    @Column(length=150) private String operation;
    private Long target;
    private int status;
}

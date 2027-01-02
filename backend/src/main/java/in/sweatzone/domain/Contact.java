package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity
@Table(name="contacts")
@Getter
@Setter
public class Contact {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(length=12) private String audience;
    private long subjectId;
    @Column(length=20) private String outcome;
    private LocalDate followUp;
    private LocalDateTime loggedAt;
    private long operatorId;
    @Column(length=250) private String note;
}

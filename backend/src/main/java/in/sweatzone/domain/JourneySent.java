package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity @Getter @Setter
@Table(name="journey_sent",uniqueConstraints=@UniqueConstraint(columnNames={"memberId","type","reference"}))
public class JourneySent {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    private long memberId;
    @Column(length=20) private String type;
    @Column(length=20) private String reference;
    private LocalDate sentOn;
}

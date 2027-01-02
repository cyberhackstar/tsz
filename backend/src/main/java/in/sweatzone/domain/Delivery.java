package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity
@Table(name="deliveries",uniqueConstraints=@UniqueConstraint(columnNames={"memberId","expiry"}))
@Getter
@Setter
public class Delivery {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long memberId;
    private LocalDate expiry;
    private LocalDateTime requestedAt;
    @Column(length=15) private String state;
}

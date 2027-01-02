package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity
@Table(name="session_packs")
@Getter
@Setter
public class SessionPack {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long memberId;
    @Column(unique=true) private long paymentId;
    private int total;
    private int remaining;
    private LocalDate expiresOn;
}

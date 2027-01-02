package in.sweatzone.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.*;

@Entity @Getter @Setter
@Table(name="club_alerts")
public class ClubAlert {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @JsonIgnore private long recipient;
    @Column(length=80) private String title;
    @Column(length=350) private String message;
    @Column(length=30) private String destination;
    private LocalDateTime createdAt;
    private boolean seen;
}

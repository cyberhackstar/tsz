package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity @Getter @Setter
@Table(name="progress_photos")
public class ProgressPhoto {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    private long memberId;
    private LocalDate takenOn;
    @Column(length=8) private String pose;
    @Column(name="image",length=2000000) private byte[] image;
}

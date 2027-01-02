package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity @Getter @Setter
@Table(name="club_brand")
public class ClubBrand {
    @Id private Long id = 1L;
    @Column(length=40) private String name = "The Sweat Zone";
    @Column(length=12) private String shortName = "TSZ";
    @Column(length=40) private String tagline = "Gym & Sports Arena";
    @Column(length=7) private String accent = "#e8c575";
    @Column(name="logo",length=1000000) private byte[] logo;
    private long version;
}

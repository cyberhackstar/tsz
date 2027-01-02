package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity @Getter @Setter
@Table(name="access_devices")
public class AccessDevice {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    private long branchId;
    @Column(length=60) private String name;
    @Column(length=12) private String kind;
    @com.fasterxml.jackson.annotation.JsonIgnore @Column(length=64,unique=true) private String keyHash;
    private LocalDateTime lastSeen;
}

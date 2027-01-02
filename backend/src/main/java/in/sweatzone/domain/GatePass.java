package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity @Getter @Setter
@Table(name="gate_passes")
public class GatePass {
    @Id private Long memberId;
    @Column(nullable=false, unique=true) private String code;
    private Instant expiresAt;
    private int tokenVersion;
}

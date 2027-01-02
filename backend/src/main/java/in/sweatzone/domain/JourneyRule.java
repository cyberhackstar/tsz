package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity @Getter @Setter
@Table(name="journey_rules")
public class JourneyRule {
    @Id @Column(length=20) private String type;
    private boolean enabled;
    private int days;
}

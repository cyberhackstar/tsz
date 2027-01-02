package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity @Getter @Setter
@Table(name="device_enrolments",uniqueConstraints={@UniqueConstraint(columnNames={"deviceId","externalId"}),@UniqueConstraint(columnNames={"deviceId","memberId"})})
public class DeviceEnrolment {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    private long deviceId;
    private long memberId;
    @Column(length=64) private String externalId;
    private LocalDate consentedOn;
    private long recordedBy;
}

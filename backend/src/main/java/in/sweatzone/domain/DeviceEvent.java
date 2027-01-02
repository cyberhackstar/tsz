package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity @Getter @Setter
@Table(name="device_events",uniqueConstraints=@UniqueConstraint(columnNames={"deviceId","eventId"}))
public class DeviceEvent {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    private long deviceId;
    @Column(length=64) private String eventId;
    private Long memberId;
    private boolean admitted;
    private LocalDateTime happenedAt;
}

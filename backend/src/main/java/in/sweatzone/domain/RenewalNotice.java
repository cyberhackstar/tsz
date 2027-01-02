package in.sweatzone.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity @Getter @Setter
@Table(name="renewal_notices",uniqueConstraints=@UniqueConstraint(columnNames={"member_id","expiry","requested_on","channel"}))
public class RenewalNotice {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="member_id") private Long memberId;
    private Long actorId;
    private LocalDate expiry;
    @Column(name="requested_on") private LocalDate requestedOn;
    @JsonIgnore @Column(length=254) private String address;
    @Column(length=16) private String channel;
    @Column(length=16) private String status;
    private LocalDateTime createdAt;
}

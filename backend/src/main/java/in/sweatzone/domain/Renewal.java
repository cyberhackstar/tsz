package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity @Getter @Setter
@Table(name="renewals",indexes=@Index(columnList="memberId, createdAt"))
public class Renewal {
    @Id private String reference;
    @Column(nullable=false,unique=true) private String linkId;
    @Column(nullable=false) private Long memberId;
    private Long membershipId;
    private String planName;
    private int months;
    private int rupees;
    private String url;
    private Instant createdAt;
    private String status;
    @Column(unique=true) private Long paymentId;
}

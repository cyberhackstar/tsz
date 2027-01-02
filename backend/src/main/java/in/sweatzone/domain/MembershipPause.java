package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import lombok.*;

@Entity
@Table(name="membership_pauses")
@Getter
@Setter
public class MembershipPause {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    private long memberId;
    private LocalDate startsOn;
    private LocalDate endsOn;
    private LocalDate requestedOn;
    @Column(length=16) private String state;
    private int creditedDays;
    private Long reviewedBy;
    private LocalDate reviewedOn;

    public long length() {
        return ChronoUnit.DAYS.between(startsOn,endsOn)+1;
    }

    public boolean expiredOn(LocalDate day) {
        return "PENDING".equals(state) && startsOn.isBefore(day);
    }
}

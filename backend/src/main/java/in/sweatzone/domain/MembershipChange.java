package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity @Immutable @Getter @NoArgsConstructor
@Table(name="membership_changes")
public class MembershipChange {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    private Long targetId;
    private String targetName;
    private Long actorId;
    private String actorName;
    @Column(length=32) private String actorRole;
    @Column(length=64) private String action;
    @Column(length=500) private String reason;
    private LocalDate beforeStart, beforeEnd, afterStart, afterEnd;
    private Long receiptId;
    private LocalDateTime changedAt;

    public MembershipChange(User target, User actor, String action, String reason,
                            LocalDate start, LocalDate end, Long receipt, LocalDateTime at) {
        targetId=target.getId();
        targetName=target.getName();
        actorId=actor==null ? null : actor.getId();
        actorName=actor==null ? "Online checkout" : actor.getName();
        actorRole=actor==null ? "SYSTEM" : actor.getRole().name();
        this.action=action;
        this.reason=reason;
        beforeStart=start;
        beforeEnd=end;
        afterStart=target.getValidFrom();
        afterEnd=target.getValidUntil();
        receiptId=receipt;
        changedAt=at;
    }
}

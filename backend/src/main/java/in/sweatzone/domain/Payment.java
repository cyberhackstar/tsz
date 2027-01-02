package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "payments")
@Getter
@Setter
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long memberId;
    private Long membershipId;
    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(unique=true) private String requestKey;
    private int amount;
    private String mode;
    private String membershipName;
    private LocalDate paidOn;
    private LocalDate validUntil;
    @org.hibernate.annotations.ColumnDefault("1")
    @Column(nullable=false) private long branchId = 1;
    private Long coachId;
    @org.hibernate.annotations.ColumnDefault("false") private boolean training;
    /** Membership days this receipt added; null on receipts from before refunds and on session packs. */
    private Integer addedDays;
    @org.hibernate.annotations.ColumnDefault("false") private boolean refunded;
    /** Set on the negative entry that reverses another receipt. */
    private Long refundOf;
    @Column(length=200) private String refundReason;
}

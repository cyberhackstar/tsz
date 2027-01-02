package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "leads")
@Getter
@Setter
public class Lead {
    @Column(length=254) private String email;
    @org.hibernate.annotations.ColumnDefault("false") private boolean emailOptIn;
    @org.hibernate.annotations.ColumnDefault("false") private boolean smsOptIn;
    @Column(length=32) private String foodChoice;
    @Column(length=32) private String experience;
    private Integer starterDays;
    @Column(length=32) private String starterState;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String phone;
    private String goal;
    private String status;
    private LocalDate createdOn;
    private LocalDate visitDate;
    private String preference;
    private LocalDate followUp;
    @Column(length=500) private String notes;
    private Long memberId;
    @org.hibernate.annotations.ColumnDefault("1")
    @Column(nullable=false) private long branchId = 1;
    @org.hibernate.annotations.ColumnDefault("'Website'")
    @Column(length=60,nullable=false) private String source = "Website";
    private Long referrerId;
    @org.hibernate.annotations.ColumnDefault("0") private int rewardDays;
    private LocalDate rewardedOn;
    private LocalDate rewardExpiry;
}

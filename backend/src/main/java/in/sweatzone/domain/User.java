package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "users")
@Getter
@Setter
public class User {
    private LocalDate birthDate;
    /** The member's own choice to let their current coach open progress photos. */
    @org.hibernate.annotations.ColumnDefault("false") private boolean sharePhotos;
    /** Default payroll commission for a trainer, as a whole percentage. */
    @org.hibernate.annotations.ColumnDefault("0") private int commissionRate;
    @Column(length=254) private String email;
    @org.hibernate.annotations.ColumnDefault("false") private boolean emailOptIn;
    @org.hibernate.annotations.ColumnDefault("false") private boolean smsOptIn;
    @Column(length=32) private String foodChoice;
    @Column(length=32) private String experience;
    private Integer starterDays;
    @Column(length=32) private String starterState;
    private LocalDate validFrom;
    @org.hibernate.annotations.ColumnDefault("0") private long membershipRevision;
    @org.hibernate.annotations.ColumnDefault("false") private boolean editDates;
    @org.hibernate.annotations.ColumnDefault("false") private boolean takePayments;
    @org.hibernate.annotations.ColumnDefault("0") private long accessRevision;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private String name;
    @Column(nullable = false, unique = true) private String phone;
    @Column(nullable = false) private String passwordHash;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private Role role;
    private boolean active = true;
    private boolean mustChangePassword;
    private int tokenVersion;
    private Long trainerId;
    private LocalDate validUntil;
    private LocalDate joinedOn;
    private String goal;
    private Integer heightCm;
    @org.hibernate.annotations.ColumnDefault("1")
    @Column(nullable=false) private long branchId = 1;
    @org.hibernate.annotations.ColumnDefault("3")
    @Column(nullable=false) private int weeklyGoal = 3;
    private boolean reminders;
    private boolean aiConsent;
    @Column(length=36,unique=true) private String badge;
    private LocalDate pauseFrom;
    private LocalDate pauseThrough;
    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(unique=true,length=36) private String inviteCode;

    public boolean paused(LocalDate date) {
        return pauseFrom!=null && !date.isBefore(pauseFrom) && !date.isAfter(pauseThrough);
    }

    public boolean canAttend(LocalDate date) {
        return active && (validFrom==null || !date.isBefore(validFrom)) && validUntil!=null && !validUntil.isBefore(date) && !paused(date);
    }
}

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
}

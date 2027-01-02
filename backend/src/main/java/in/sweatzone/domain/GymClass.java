package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "gym_classes")
@Getter
@Setter
public class GymClass {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    @Enumerated(EnumType.STRING) private DayOfWeek dayOfWeek;
    private LocalTime startTime;
    private int capacity;
    @Column(nullable=false) private boolean retired;
    private Long trainerId;
    @org.hibernate.annotations.ColumnDefault("1")
    @Column(nullable=false) private long branchId = 1;
}

package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "attendance", uniqueConstraints = @UniqueConstraint(columnNames = {"memberId", "date"}))
@Getter
@Setter
public class Attendance {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long memberId;
    private LocalDate date;
    private LocalTime time;
    @org.hibernate.annotations.ColumnDefault("1")
    @Column(nullable=false) private long branchId = 1;
}

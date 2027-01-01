package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "lifts")
@Getter
@Setter
public class Lift {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long memberId;
    private LocalDate date;
    private String exercise;
    private int sets;
    private int reps;
    private double weightKg;
}

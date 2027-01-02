package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity
@Table(name="pay_runs",uniqueConstraints=@UniqueConstraint(columnNames={"trainerId","period"}))
@Getter
@Setter
public class PayRun {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long trainerId;
    @Column(length=7) private String period;
    private int basePay;
    private int rate;
    private long sales;
    private int commission;
    @Column(unique=true) private long expenseId;
    private LocalDate recordedOn;
}

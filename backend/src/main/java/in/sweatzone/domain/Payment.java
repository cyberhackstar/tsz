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
    private int amount;
    private String mode;
    private String membershipName;
    private LocalDate paidOn;
    private LocalDate validUntil;
}

package in.sweatzone.domain;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name="benefit_rules")
@Getter
@Setter
public class BenefitRules {
    @Id private Long id = 1L;
    @Version private long version;
    private int pauseDays;
    private int referralDays;
}

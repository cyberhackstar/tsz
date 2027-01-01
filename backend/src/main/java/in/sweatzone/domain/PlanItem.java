package in.sweatzone.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.*;
import lombok.*;

/** One exercise in a workout plan, or one food in a diet plan. */
@Embeddable
@Getter
@Setter
public class PlanItem {
    @NotBlank @Column(name = "plan_day") private String day;
    private String slot;
    @NotBlank private String name;
    private Integer sets;
    private String reps;
    private Integer restSec;
    private String quantity;
    private Integer kcal;
    private Integer protein;
    private String note;
}

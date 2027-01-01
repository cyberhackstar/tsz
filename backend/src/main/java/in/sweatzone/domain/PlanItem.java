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
    @NotBlank @Pattern(regexp="Daily|Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday") @Column(name = "plan_day") private String day;
    private String slot;
    @NotBlank private String name;
    @Min(0) @Max(100) private Integer sets;
    private String reps;
    @Min(0) @Max(3600) private Integer restSec;
    private String quantity;
    @Min(0) @Max(10000) private Integer kcal;
    @Min(0) @Max(1000) private Integer protein;
    private String note;
}

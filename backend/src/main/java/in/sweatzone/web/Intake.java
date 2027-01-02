package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import in.sweatzone.domain.Lead;
import jakarta.validation.constraints.*;

public record Intake(
    @Email @Size(max=254) @Pattern(regexp="|[^\\s<>,;\\p{Cntrl}]+@[^\\s<>,;\\p{Cntrl}]+\\.[^\\s<>,;\\p{Cntrl}]+") String email,
    boolean emailOptIn, boolean smsOptIn,
    @Pattern(regexp="VEGETARIAN|VEGAN|MIXED") String foodChoice,
    @Pattern(regexp="NEW|REGULAR") String experience,
    @Min(2) @Max(4) Integer starterDays,
    @Pattern(regexp="AUTO|REVIEW|LATER") String starterState) {

    String address() {
        return email==null || email.isBlank()?null:email;
    }

    void check() {
        if(emailOptIn && address()==null) throw bad("Enter an email for email reminders.");
        if("AUTO".equals(starterState) && (foodChoice==null || experience==null || starterDays==null))
            throw bad("Choose a dietary preference, experience and weekly schedule first.");
    }

    void capture(Lead lead) {
        check();
        lead.setEmail(address());
        lead.setEmailOptIn(emailOptIn);
        lead.setSmsOptIn(smsOptIn);
        lead.setFoodChoice(foodChoice);
        lead.setExperience(experience);
        lead.setStarterDays(starterDays);
        lead.setStarterState(starterState);
    }

    // A public enquiry alone is never proof that someone controls a phone or email address.
    static Intake from(Lead lead) {
        return new Intake(lead.getEmail(),false,false,lead.getFoodChoice(),lead.getExperience(),
            lead.getStarterDays(),lead.getStarterState());
    }
}

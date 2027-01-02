package in.sweatzone.repo;

import in.sweatzone.domain.JourneyRule;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface JourneyRuleRepo extends JpaRepository<JourneyRule, String> {

}

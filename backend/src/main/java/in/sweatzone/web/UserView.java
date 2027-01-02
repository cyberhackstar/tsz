package in.sweatzone.web;

import static in.sweatzone.security.Access.bad;
import static in.sweatzone.security.Access.notFound;

import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

public record UserView(Long id, String name, String phone, Role role, boolean active,
        boolean mustChangePassword, Long trainerId, LocalDate validUntil, LocalDate joinedOn,
        String goal, Integer heightCm, long branchId, LocalDate pauseFrom, LocalDate pauseThrough) {
    static UserView of(User u) {
        return new UserView(u.getId(), u.getName(), u.getPhone(), u.getRole(), u.isActive(),
            u.isMustChangePassword(), u.getTrainerId(), u.getValidUntil(), u.getJoinedOn(),
            u.getGoal(), u.getHeightCm(), u.getBranchId(), u.getPauseFrom(), u.getPauseThrough());
    }
}

package in.sweatzone.security;

import in.sweatzone.domain.Role;
import in.sweatzone.domain.User;
import in.sweatzone.repo.UserRepo;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** The one place that decides whose records a signed-in user may touch. */
@Component
public class Access {
    private final UserRepo users;

    public Access(UserRepo users) {
        this.users = users;
    }

    public Long currentId() {
        return Long.valueOf(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    public User me() {
        return users.findById(currentId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    /** Admin: any member. Trainer: assigned members. Member: only themselves. */
    public User member(Long id) {
        var me = me();
        var target = users.findById(id)
            .filter(u -> u.getRole() == Role.MEMBER)
            .orElseThrow(Access::notFound);
        boolean allowed = switch (me.getRole()) {
            case ADMIN -> true;
            case TRAINER -> me.getId().equals(target.getTrainerId());
            case MEMBER -> me.getId().equals(target.getId());
        };
        if (!allowed) {
            throw notFound();
        }
        return target;
    }

    public static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
    }

    public static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}

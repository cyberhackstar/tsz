package in.sweatzone.web;

import in.sweatzone.domain.ClubAlert;
import in.sweatzone.repo.ClubAlertRepo;
import in.sweatzone.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
public class Alerts {
    private final ClubAlertRepo alerts;
    private final Access access;
    private final Clock clock;
    private final org.springframework.context.ApplicationEventPublisher events;

    // Write in the same transaction as the activity. Push follows after commit.
    @Transactional(propagation=Propagation.MANDATORY)
    public void send(long recipient,String title,String message,String destination) {
        var a=new ClubAlert();
        a.setRecipient(recipient);
        a.setTitle(title);
        a.setMessage(message);
        a.setDestination(destination);
        a.setCreatedAt(LocalDateTime.now(clock));
        alerts.save(a);
        events.publishEvent(a); // pushed to devices only after this transaction commits
    }

    @GetMapping
    public List<ClubAlert> list() {
        return alerts.findTop40ByRecipientOrderByIdDesc(access.currentId());
    }

    public record Read(@NotEmpty @Size(max=40) List<@NotNull Long> ids) {}
    @PutMapping("/read")
    @Transactional
    public void read(@Valid @RequestBody Read body) {
        alerts.markSeen(access.currentId(),body.ids());
    }
}

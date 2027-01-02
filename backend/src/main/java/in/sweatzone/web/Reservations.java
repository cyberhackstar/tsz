package in.sweatzone.web;

import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
@Transactional(propagation=Propagation.MANDATORY)
public class Reservations {
    private final BookingRepo bookings;
    private final GymClassRepo classes;
    private final Alerts alerts;
    private final Clock clock;
    private static final DateTimeFormatter DISPLAY=DateTimeFormatter.ofPattern("EEE d MMM, h:mm a",Locale.ENGLISH);

    static String label(GymClass c,LocalDate date) {
        return c.getName()+" · "+date.atTime(c.getStartTime()).format(DISPLAY)+" IST";
    }

    // All changes to a queue take the class lock. Always lock the member first if needed.
    public void release(GymClass c,long member,LocalDate date) {
        var seat=bookings.findByClassIdAndMemberIdAndDate(c.getId(),member,date);
        if(seat.isEmpty())return;
        bookings.delete(seat.get());
        if(!seat.get().isWaitlisted()) {
            bookings.findFirstByClassIdAndDateAndWaitlistedTrueOrderByIdAsc(c.getId(),date).ifPresent(next->{
                next.setWaitlisted(false);
                alerts.send(next.getMemberId(),"You’re off the waitlist",label(c,date)+". Your place is confirmed.","classes");
            });
        }
    }

    public void releaseUpcoming(long member) {
        var now=LocalDateTime.now(clock);
        for(var id:bookings.classesFrom(member,now.toLocalDate())) {
            classes.lockById(id).ifPresent(c->{
                for(var row:bookings.findByClassIdAndMemberIdAndDateGreaterThanEqual(id,member,now.toLocalDate())) {
                    if(row.getDate().atTime(c.getStartTime()).isAfter(now)) release(c,member,row.getDate());
                }
            });
        }
    }
}

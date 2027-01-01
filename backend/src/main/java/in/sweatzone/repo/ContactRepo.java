package in.sweatzone.repo;

import in.sweatzone.domain.Contact;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface ContactRepo extends JpaRepository<Contact, Long> {
    @Query("select c from Contact c where c.id in (select max(d.id) from Contact d group by d.audience,d.subjectId)")
    List<Contact> latest();
    List<Contact> findTop25ByAudienceAndSubjectIdOrderByIdDesc(String audience,long subjectId);
}

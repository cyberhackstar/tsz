package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity @Getter @Setter
@Table(name="journal", indexes=@Index(columnList="memberId, id"))
public class JournalEntry {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false) private Long memberId;
    @Column(nullable=false) private Long authorId;
    private String author;
    @Enumerated(EnumType.STRING) private Role role;
    private LocalDateTime sentAt;
    @Column(length=1000, nullable=false) private String message;
}

package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "plans")
@Getter
@Setter
public class Plan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING) private PlanType type;
    private Long memberId;
    private Long authorId;
    @Column(nullable = false) private String title;
    @Column(length = 1000) private String notes;
    private LocalDate updatedOn;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "plan_items")
    @OrderColumn(name = "item_order")
    private List<PlanItem> items = new ArrayList<>();
}

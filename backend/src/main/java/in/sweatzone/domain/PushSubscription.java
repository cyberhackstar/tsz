package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity @Getter @Setter
@Table(name="push_subscriptions")
public class PushSubscription {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    private long userId;
    private int tokenVersion;
    @Column(length=500,unique=true) private String endpoint;
    @Column(length=100) private String p256dh;
    @Column(length=40) private String auth;
}

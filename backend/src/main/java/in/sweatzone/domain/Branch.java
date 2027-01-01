package in.sweatzone.domain;

import jakarta.persistence.*;
import java.time.*;
import lombok.*;

@Entity
@Table(name="branches")
@Getter
@Setter
public class Branch {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(length=80,unique=true,nullable=false) private String name;
    @Column(length=200,nullable=false) private String address;
    @Column(length=10,nullable=false) private String phone;
    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(length=64,unique=true) private String deviceHash;
}

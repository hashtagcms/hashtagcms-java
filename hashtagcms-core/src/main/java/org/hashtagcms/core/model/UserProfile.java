package org.hashtagcms.core.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.time.LocalDate;

@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "user_profiles")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class UserProfile extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    private String fatherName;
    private String motherName;
    private String idCardType;
    private String idCardNumber;
    private String mobile;
    private LocalDate dateOfBirth;
    private String gender;

    @Override
    public Long getPrimaryKey() {
        return id;
    }

    @Override
    public boolean enableSoftDelete() {
        return true;
    }
}

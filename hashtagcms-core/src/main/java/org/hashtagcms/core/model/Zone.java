package org.hashtagcms.core.model;

import org.hashtagcms.core.model.BaseEntity;
import org.hashtagcms.core.model.CrudTimeProp;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "zones")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Zone extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;


    @Override
    public Long getPrimaryKey() {
        return id;
    }

    @Override
    public boolean enableSoftDelete() {
        return false;
    }
}

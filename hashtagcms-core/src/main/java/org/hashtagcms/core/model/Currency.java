package org.hashtagcms.core.model;

import org.hashtagcms.core.model.BaseEntity;
import org.hashtagcms.core.model.CrudTimeProp;
import jakarta.persistence.*;

import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "currencies")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Currency extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String isoCode;
    private String isoCodeNum;
    private String sign;
    private Byte blank;
    private Byte format;
    private Byte decimals;
    private Double conversionRate;

    @Override
    public Long getPrimaryKey() {
        return id;
    }

    @Override
    public boolean enableSoftDelete() {
        return false;
    }
}

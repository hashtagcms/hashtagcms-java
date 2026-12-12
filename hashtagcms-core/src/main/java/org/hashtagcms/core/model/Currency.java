package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import org.hashtagcms.core.model.BaseEntity;
import org.hashtagcms.core.model.CrudTimeProp;
import jakarta.persistence.*;

import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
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

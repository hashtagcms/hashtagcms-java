package org.hashtagcms.core.model;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.io.Serializable;


@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "hooks")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Hook extends CrudTimeProp implements Serializable {

    @Id
    private long id;

    private String alias;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    private String description;

    private String direction;

    private String name;
}

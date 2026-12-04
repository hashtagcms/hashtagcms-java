package org.hashtagcms.core.model;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "modules")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Module extends CrudTimeProp implements Serializable {

    @Id
    private long id;

    private String alias;

    // ??
    private String cacheGroup;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    private String dataHandler;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    private String dataKeyMap;

    private String dataType;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    private String description;

    // ??
    private byte individualCache;

    private byte isSeoModule;

    private String linkedModule;

    private byte liveEdit;

    private String methodType;

    private String name;

    private String queryAs;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    private String queryStatement;

    private String serviceParams;

    private String headers;

    private byte shared;

    private Long siteId;

    private String viewName;

}

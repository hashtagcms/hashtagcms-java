package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "modules")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Module extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) // the database assigns the id (MySQL AUTO_INCREMENT, PostgreSQL IDENTITY)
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

    /** A mandatory module that returns no rows makes the page a 404 (PHP {@code is_mandatory}). */
    private byte isMandatory;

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

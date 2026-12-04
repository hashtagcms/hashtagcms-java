package org.hashtagcms.core.model;

import jakarta.persistence.*;
import lombok.Data;

import java.io.Serializable;
import java.lang.reflect.Field;
import java.util.Date;

/**
 * Base {@code @MappedSuperclass} for every HashtagCMS entity. Provides the
 * audit timestamps ({@code created_at}, {@code updated_at}, {@code deleted_at})
 * and, by implementing {@link BaseEntity}, makes every subclass usable by the
 * generic CRUD / Eloquent query layer out of the box.
 *
 * <p>{@link #getPrimaryKey()} is resolved reflectively from the field annotated
 * with {@link Id} or {@link EmbeddedId}, so consumer entities need no boilerplate.
 * Subclasses may override it with a direct accessor (covariant return) for speed.</p>
 */
@MappedSuperclass
@Data
public class CrudTimeProp implements BaseEntity<Serializable>, Serializable {

    @Column(name = "created_at")
    @Temporal(TemporalType.TIMESTAMP)
    private Date createdAt;

    @Column(name = "updated_at")
    @Temporal(TemporalType.TIMESTAMP)
    private Date updatedAt;


    @Column(name = "deleted_at")
    @Temporal(TemporalType.TIMESTAMP)
    private Date deletedAt;

    @PrePersist
    protected void onCreate() {
        Date now = new Date();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = new Date();
    }

    /**
     * Reflectively returns the value of the {@link Id}/{@link EmbeddedId} field,
     * walking up the class hierarchy. Subclasses may override with a typed accessor.
     *
     * @return the primary-key value, or {@code null} if none is set / found.
     */
    @Override
    public Serializable getPrimaryKey() {
        Class<?> type = this.getClass();
        while (type != null && type != Object.class) {
            for (Field field : type.getDeclaredFields()) {
                if (field.isAnnotationPresent(Id.class) || field.isAnnotationPresent(EmbeddedId.class)) {
                    try {
                        field.setAccessible(true);
                        Object value = field.get(this);
                        return (value instanceof Serializable s) ? s : null;
                    } catch (IllegalAccessException e) {
                        return null;
                    }
                }
            }
            type = type.getSuperclass();
        }
        return null;
    }

}

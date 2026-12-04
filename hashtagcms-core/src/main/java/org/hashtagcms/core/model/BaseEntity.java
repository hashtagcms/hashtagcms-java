package org.hashtagcms.core.model;

/**
 * Contract exposed by every HashtagCMS entity so that the generic CRUD / query
 * layer can operate on it uniformly (primary key access and soft-delete policy).
 *
 * <p>Consumers of HashtagCMS do <b>not</b> need to implement this
 * interface directly: any entity that extends {@link CrudTimeProp} (the shipped
 * {@code @MappedSuperclass}) is already a {@code BaseEntity} with a reflective
 * primary-key resolver and soft-delete enabled by default. Override
 * {@link #getPrimaryKey()} for a faster/explicit accessor, or
 * {@link #enableSoftDelete()} to opt out of soft deletes.</p>
 *
 * @param <ID> the primary-key type (e.g. {@code Long} or a composite id class)
 */
public interface BaseEntity<ID> {

    /**
     * @return the entity's primary-key value (never persists a hard-coded id).
     */
    ID getPrimaryKey();

    /**
     * @return {@code true} to soft-delete (set {@code deleted_at}) instead of
     *         removing the row. Defaults to {@code true} because every shipped
     *         entity carries a {@code deleted_at} column via {@link CrudTimeProp}.
     */
    default boolean enableSoftDelete() {
        return true;
    }

}

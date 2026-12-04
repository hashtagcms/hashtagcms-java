package org.hashtagcms.core.eloquent;

import jakarta.persistence.*;

import java.lang.reflect.Field;
import java.util.*;

import org.apache.commons.lang3.reflect.FieldUtils;

public class WrapperUtility {

     static <T> String getTableName(Class<T> clazz) {
        if (clazz.isAnnotationPresent(Table.class)) {
            String name = clazz.getAnnotation(Table.class).name();
            if (!name.isEmpty()) {
                return name;
            }
        }

        Entity entityAnn = clazz.getAnnotation(Entity.class);
        if (entityAnn != null && !entityAnn.name().isEmpty()) {
            return entityAnn.name();
        }

        return clazz.getSimpleName();
    }

    /**
     * The primary key column, or for a composite key its first column. Use
     * {@link #getPrimaryKeys(Class)} when the entity may have a composite key.
     */
    static <T> String getPrimaryKey(Class<T> clazz) {
        return getPrimaryKeys(clazz).getFirst();
    }

    /**
     * All primary key columns, in declaration order. Handles a single {@code @Id}, several
     * {@code @Id} fields (with {@code @IdClass}) and an {@code @EmbeddedId}, whose columns are
     * the embeddable's fields (honouring {@code @Column} names and {@code @AttributeOverride}s).
     * Fields without {@code @Column(name)} use Spring Boot's default naming (camelCase to snake_case).
     */
    static <T> List<String> getPrimaryKeys(Class<T> clazz) {
        List<String> keys = new ArrayList<>();
        for (Field field : FieldUtils.getAllFieldsList(clazz)) {
            if (field.isAnnotationPresent(EmbeddedId.class)) {
                Map<String, String> overrides = attributeOverrides(field);
                for (Field part : persistentFields(field.getType())) {
                    String column = overrides.getOrDefault(part.getName(), columnName(part));
                    keys.add(column);
                }
                return keys;
            }
            if (field.isAnnotationPresent(Id.class)) {
                keys.add(columnName(field));
            }
        }
        if (keys.isEmpty()) {
            throw new IllegalArgumentException("No @Id or @EmbeddedId found on " + clazz.getSimpleName());
        }
        return keys;
    }

    /**
     * Column-to-value map for a composite key given as a {@code Map} (column or field name to
     * value) or as the {@code @Embeddable} id object itself.
     */
    static Map<String, Object> compositeKeyValues(Object id) {
        Map<String, Object> values = new LinkedHashMap<>();
        if (id instanceof Map<?, ?> map) {
            map.forEach((k, v) -> values.put(toSnakeCase(String.valueOf(k)), v));
            return values;
        }
        if (id == null) {
            throw new IllegalArgumentException("A composite key value cannot be null");
        }
        for (Field part : persistentFields(id.getClass())) {
            try {
                part.setAccessible(true);
                values.put(columnName(part), part.get(id));
            } catch (IllegalAccessException e) {
                throw new IllegalArgumentException("Cannot read key field " + part.getName(), e);
            }
        }
        return values;
    }

    private static List<Field> persistentFields(Class<?> type) {
        List<Field> result = new ArrayList<>();
        for (Field f : FieldUtils.getAllFieldsList(type)) {
            int mod = f.getModifiers();
            if (!java.lang.reflect.Modifier.isStatic(mod) && !java.lang.reflect.Modifier.isTransient(mod)
                    && !f.isAnnotationPresent(Transient.class)) {
                result.add(f);
            }
        }
        return result;
    }

    private static Map<String, String> attributeOverrides(Field field) {
        Map<String, String> map = new HashMap<>();
        List<AttributeOverride> list = new ArrayList<>();
        if (field.isAnnotationPresent(AttributeOverride.class)) {
            list.add(field.getAnnotation(AttributeOverride.class));
        }
        if (field.isAnnotationPresent(AttributeOverrides.class)) {
            list.addAll(Arrays.asList(field.getAnnotation(AttributeOverrides.class).value()));
        }
        for (AttributeOverride o : list) {
            map.put(o.name(), o.column().name());
        }
        return map;
    }

    private static String columnName(Field field) {
        Column column = field.getAnnotation(Column.class);
        if (column != null && !column.name().isEmpty()) {
            return column.name();
        }
        return toSnakeCase(field.getName());
    }

    static String toSnakeCase(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    static <T> boolean isDeletedAtFieldPresent(Class<T> clazz) {
        for (Field field : FieldUtils.getAllFieldsList(clazz)) {
            if (field.getName().equals(Constants.DELETED_AT) ) {
                return true;
            } else if (field.isAnnotationPresent(Column.class) && field.getAnnotation(Column.class).name().equals(Constants.DELETED_AT)) {
                return true;
            }
        }
        return false;
    }

     static <T> boolean isPublishStatusFieldPresent(Class<T> clazz) {
        for (Field field : FieldUtils.getAllFieldsList(clazz)) {
            if (field.getName().equals(Constants.PUBLISH_STATUS) ) {
                return true;
            } else if (field.isAnnotationPresent(Column.class) && field.getAnnotation(Column.class).name().equals(Constants.PUBLISH_STATUS)) {
                return true;
            }
        }
        return false;
    }

}

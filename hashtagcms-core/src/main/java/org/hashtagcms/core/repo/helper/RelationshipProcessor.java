package org.hashtagcms.core.repo.helper;

import org.hashtagcms.core.config.HasOne;
import org.hashtagcms.core.config.JoinType;
import org.hashtagcms.core.dto.*;
import org.hashtagcms.core.model.CrudTimeProp;
import jakarta.persistence.*;
import jakarta.persistence.metamodel.EntityType;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Session;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.*;

@Slf4j
@Component
public class RelationshipProcessor {

    @Autowired
    private EntityManager entityManager;


    public <T> Map<String, RshipMeta> getDataWithInfo(Class<T> clazz) {

        Map<String, RshipMeta> rshipMap = new HashMap<>();
        Field[] fields = clazz.getDeclaredFields();
        String pkField = getPrimaryKeyName(clazz);

        Set<Field> hasOneFields = new HashSet<>();

        for (Field field : fields) {
            if (field.isAnnotationPresent(HasOne.class)) {
                hasOneFields.add(field);
            } else {
                RshipMeta rshipMeta = relationShipType(field, pkField);
                log.debug("{}", rshipMeta);
                if (rshipMeta.getRelationshipType() != null) {
                    rshipMap.put(field.getName(), rshipMeta);
                }
            }
        }

        for (Field field : hasOneFields) {
            rshipMap.put(field.getName(), buildHasOne(clazz.getSimpleName(), field, rshipMap));
        }

        return rshipMap;
    }

    public <T> Map<String, String> getColumnNames(Class<T> clazz) {
        Map<String, String> columnNames = new HashMap<>();
        Field[] fields = clazz.getDeclaredFields();
        for (Field field : fields) {
            if (field.isAnnotationPresent(Column.class)) {
                Column column = field.getAnnotation(Column.class);
                String colName = column.name();
                if (colName != null && !colName.isEmpty()) {
                    columnNames.put(colName, field.getName());
                    String stripped = colName.replace("`", "").trim();
                    columnNames.put(stripped, field.getName());
                }
                columnNames.put(camelToSnake(field.getName()), field.getName());
                columnNames.put(field.getName(), field.getName());
            } else {
                // Accept both the snake_case column key (as the CMS sends, e.g. iso_code)
                // and the raw camelCase field name.
                columnNames.put(camelToSnake(field.getName()), field.getName());
                columnNames.put(field.getName(), field.getName());
            }
        }

        if (CrudTimeProp.class.isAssignableFrom(clazz)) {
            columnNames.put("deleted_at", "deletedAt");
            columnNames.put("created_at", "createdAt");
            columnNames.put("updated_at", "updatedAt");
        }

        return columnNames;
    }

    /** camelCase -> snake_case (e.g. displayTaxLabel -> display_tax_label). */
    private static String camelToSnake(String name) {
        StringBuilder sb = new StringBuilder(name.length() + 4);
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0) {
                    sb.append('_');
                }
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * Determine relationship metadata for the given field.
     */
    private RshipMeta relationShipType(final Field field, final String pkField) {
        Class<?> relatedClass = resolveFieldType(field);
        Table relatedTable = relatedClass.getAnnotation(Table.class);

        if (relatedTable == null) {
            log.warn("Field {} refers to class {} without @Table annotation", field.getName(), relatedClass.getName());
            return emptyMeta();
        }

        String tableName = relatedTable.name();

        if (field.isAnnotationPresent(OneToOne.class)) {
            return buildOneToOne(field, relatedClass, tableName, pkField);
        } else if (field.isAnnotationPresent(ManyToOne.class)) {
            return buildManyToOne(field, relatedClass, tableName);
        } else if (field.isAnnotationPresent(OneToMany.class)) {
            return buildOneToMany(field, relatedClass, tableName, pkField);
        } else if (field.isAnnotationPresent(ManyToMany.class)) {
            return buildManyToMany(field, relatedClass, tableName, pkField);
        }

        return emptyMeta();
    }

    // TODO: Check if type of both the fields are same ??
    private RshipMeta buildHasOne(final String entityName,
                                  final Field field,
                                  final Map<String, RshipMeta> rshipMetaMap) {
        HasOne hasOne = field.getAnnotation(HasOne.class);
        String mappedBy = hasOne.mappedBy();
        HasOneRshipMeta.HasOneRshipMetaBuilder builder = HasOneRshipMeta.builder();

        if (rshipMetaMap.get(mappedBy) instanceof SimpleRshipMeta rshipMeta) {
            builder.relationshipType(HasOne.class.getSimpleName())
                    .alias(field.getName())
                    .fieldType(rshipMeta.getFieldType())
                    .joinType(JoinType.LEFT);
            builder.relatedRship(rshipMeta)
                    .idField(hasOne.linkedId())
                    .idValue(hasOne.linkedIValue());
            return builder.build();
        } else {
            throw new RuntimeException(String.format("Related One To Many relationship : [%s] is not declared in : [%s]", mappedBy, entityName));
        }
    }

    private RshipMeta buildManyToMany(final Field field,
                                      final Class<?> relatedClass,
                                      final String relatedTableName,
                                      final String pkField) {

        ManyToMany manyToMany = field.getAnnotation(ManyToMany.class);
        JoinTable joinTable;

        ManyToManyRshipMeta.ManyToManyRshipMetaBuilder builder = ManyToManyRshipMeta.builder()
                .relationshipType(ManyToMany.class.getSimpleName())
                .otherEntity(relatedTableName)
                .joinType(JoinType.LEFT)
                .fieldType(relatedClass)
                .alias(field.getName());

        // Lambda to convert JoinColumn[] to List<JoinColumnMeta>

        if (manyToMany.mappedBy().isEmpty()) {
            joinTable = field.getAnnotation(JoinTable.class);
            // Owning side → build JoinColumnMeta lists
            List<JoinColumnMeta> leftCols = Arrays.stream(joinTable.joinColumns())
                    .map(jc -> createJoinColumnMeta(jc, pkField))
                    .toList();

            List<JoinColumnMeta> rightCols = Arrays.stream(joinTable.inverseJoinColumns())
                    .map(jc -> createJoinColumnMeta(jc, getPrimaryKeyName(relatedClass)))
                    .toList();

            return builder.joinColumns(leftCols).inverseJoinColumns(rightCols).joinTable(joinTable.name()).build();
        } else {
            // Inverse side
            try {
                Field owningSideField = relatedClass.getDeclaredField(manyToMany.mappedBy());
                JoinTable owningJoinTable = owningSideField.getAnnotation(JoinTable.class);
                builder.joinTable(owningJoinTable.name());

                builder.joinColumns(
                        Arrays.stream(owningJoinTable.inverseJoinColumns())
                                .map(jc -> createJoinColumnMeta(jc, getPrimaryKeyName(relatedClass)))
                                .toList()
                );

                builder.inverseJoinColumns(
                        Arrays.stream(owningJoinTable.joinColumns())
                                .map(jc -> createJoinColumnMeta(jc, pkField))
                                .toList()
                );
                return builder.joinTable(owningJoinTable.name()).build();
            } catch (Exception ex) {
                log.error("Mapped field '{}' not found in {}", manyToMany.mappedBy(), relatedClass.getName(), ex);
                return emptyMeta();
            }
        }
    }

    private JoinColumnMeta createJoinColumnMeta(final JoinColumn joinColumn, final String pkField) {
        return JoinColumnMeta.builder()
                .fk(joinColumn.name())
                .referencedColumn(joinColumn.referencedColumnName().isEmpty() ? pkField : joinColumn.referencedColumnName())
                .build();
    }

    private RshipMeta buildOneToMany(final Field field, final Class<?> relatedClass,
                                     final String relatedTableName, final String pkField) {
        OneToMany oneToMany = field.getAnnotation(OneToMany.class);
        SimpleRshipMeta.SimpleRshipMetaBuilder builder = SimpleRshipMeta.builder()
                .relationshipType(OneToMany.class.getSimpleName())
                .otherTable(relatedTableName)
                .joinType(JoinType.LEFT)
                .fieldType(relatedClass)
                .alias(field.getName());

        String mappedBy = oneToMany.mappedBy();

        // Inverse side
        try {
            Field mappedField = relatedClass.getDeclaredField(mappedBy);
            builder.joinCol(pkField);
            builder.referenceCol(resolveJoinColumnName(mappedField));
        } catch (NoSuchFieldException ex) {
            log.error("Mapped field '{}' not found in {}", mappedBy, relatedClass.getName(), ex);
            return emptyMeta();
        }

        return builder.build();
    }

    private RshipMeta buildManyToOne(final Field field, final Class<?> relatedClass,
                                     final String relatedTableName) {

        SimpleRshipMeta.SimpleRshipMetaBuilder builder = SimpleRshipMeta.builder()
                .relationshipType(ManyToOne.class.getSimpleName())
                .otherTable(relatedTableName)
                .fieldType(relatedClass)
                .joinType(JoinType.LEFT)
                .alias(field.getName());

        // Owning side
        builder.referenceCol(getPrimaryKeyName(relatedClass));
        builder.joinCol(resolveJoinColumnName(field));

        return builder.build();
    }

    private RshipMeta buildOneToOne(final Field field, final Class<?> relatedClass,
                                    final String relatedTableName, final String pkField) {
        OneToOne oneToOne = field.getAnnotation(OneToOne.class);
        String mappedBy = oneToOne.mappedBy();

        SimpleRshipMeta.SimpleRshipMetaBuilder builder = SimpleRshipMeta.builder()
                .relationshipType(OneToOne.class.getSimpleName())
                .otherTable(relatedTableName)
                .joinType(JoinType.LEFT)
                .fieldType(relatedClass)
                .alias(field.getName());

        if (mappedBy.isEmpty()) {
            // Owning side
            builder.referenceCol(getPrimaryKeyName(relatedClass));
            builder.joinCol(resolveJoinColumnName(field));
        } else {
            // Inverse side
            try {
                Field mappedField = relatedClass.getDeclaredField(mappedBy);
                builder.joinCol(pkField);
                builder.referenceCol(resolveJoinColumnName(mappedField));
            } catch (NoSuchFieldException ex) {
                log.error("Mapped field '{}' not found in {}", mappedBy, relatedClass.getName(), ex);
                return emptyMeta();
            }
        }

        return builder.build();
    }

    private String resolveJoinColumnName(Field field) {
        JoinColumn joinColumn = field.getAnnotation(JoinColumn.class);
        if (joinColumn != null && !joinColumn.name().isEmpty()) {
            return joinColumn.name();
        }
        return field.getName() + "_id";
    }

    private static Class<?> resolveFieldType(Field field) {
        if (!(field.getGenericType() instanceof ParameterizedType)) {
            return field.getType(); // Simple type
        }
        ParameterizedType pt = (ParameterizedType) field.getGenericType();
        Type arg = pt.getActualTypeArguments()[0];
        return (arg instanceof Class<?>) ? (Class<?>) arg : field.getType();
    }

    private String getPrimaryKeyName(Class<?> entityClass) {
        Session session = entityManager.unwrap(Session.class);
        EntityType<?> entityType = session.getMetamodel().entity(entityClass);
        return entityType.getId(entityType.getIdType().getJavaType()).getName();
    }

    private RshipMeta emptyMeta() {
        return RshipMeta.builder().build();
    }
}

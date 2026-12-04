package org.hashtagcms.core.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Keeps a flag that the entity reads as 0/1 ({@code Integer}) while the database column is a real boolean (PostgreSQL, as in the PHP HashtagCMS schema).
 * MySQL's tinyint(1) accepts the same values, so one mapping serves both. Apply with {@code @Convert(converter = IntegerBooleanConverter.class)}.
 */
@Converter
public class IntegerBooleanConverter implements AttributeConverter<Integer, Boolean> {

    @Override
    public Boolean convertToDatabaseColumn(Integer attribute) {
        return attribute == null ? null : attribute != 0;
    }

    @Override
    public Integer convertToEntityAttribute(Boolean dbData) {
        return dbData == null ? null : (dbData ? 1 : 0);
    }
}

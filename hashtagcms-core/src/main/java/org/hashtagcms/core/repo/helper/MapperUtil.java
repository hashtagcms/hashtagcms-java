package org.hashtagcms.core.repo.helper;

import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
public class MapperUtil {

    public static void copyNonNullFields(Object source, Object target) {

        try {
            for (Field field : source.getClass().getDeclaredFields()) {
                field.setAccessible(true);
                Object value = field.get(source);
                if (value != null) {
                    field.set(target, value);
                }
            }
        } catch (IllegalAccessException e) {
            throw new RuntimeException("Error copying fields", e);
        }
    }

    public static void populateEntityFromMap(Object target, Map<String, Object> data) {
        Class<?> clazz = target.getClass();

        for (Map.Entry<String, Object> entry : data.entrySet()) {
            String fieldName = entry.getKey();
            Object value = entry.getValue();

            try {
                Field field = clazz.getDeclaredField(fieldName);
                field.setAccessible(true);

                // Simple type conversion (Integer → Long, etc.)
                if (value != null) {
                    Class<?> fieldType = field.getType();

                    if (fieldType.isAssignableFrom(value.getClass())) {
                        field.set(target, value);
                    } else if (fieldType == Long.class && value instanceof Number) {
                        field.set(target, ((Number) value).longValue());
                    } else if (fieldType == Integer.class && value instanceof Number) {
                        field.set(target, ((Number) value).intValue());
                    } else if (fieldType == Byte.class && value instanceof Number) {
                        field.set(target, ((Number) value).byteValue());
                    } else if (fieldType == String.class) {
                        field.set(target, String.valueOf(value));
                    } else {
                        // fallback – attempt to set directly
                        field.set(target, value);
                    }
                }
            } catch (NoSuchFieldException | IllegalAccessException ignore ) {
                // TODO: Correct this
                log.error("Error while filling data");
            }
        }
    }

    public static List<Map<String, Object>> nestResults(List<Map<String, Object>> flatResults) {
        List<Map<String, Object>> nestedList = new ArrayList<>();

        for (Map<String, Object> row : flatResults) {
            Map<String, Object> nestedRow = new HashMap<>();

            for (Map.Entry<String, Object> entry : row.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();

                if (key.contains(".")) {
                    String[] parts = key.split("\\.");
                    String objectName = parts[0];
                    String fieldName = parts[1];

                    Map<String, Object> nestedObj = (Map<String, Object>) nestedRow
                            .computeIfAbsent(objectName, k -> new HashMap<>());

                    nestedObj.put(fieldName, value);
                } else {
                    nestedRow.put(key, value);
                }
            }

            nestedList.add(nestedRow);
        }

        return nestedList;
    }
}

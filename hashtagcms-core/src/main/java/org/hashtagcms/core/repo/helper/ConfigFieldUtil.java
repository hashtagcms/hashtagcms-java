package org.hashtagcms.core.repo.helper;

import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.Field;

@Slf4j
public class ConfigFieldUtil {

    @SuppressWarnings("unchecked")
    public static <V, T> V getFieldValue(T target, String fieldName, Class<V> type) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return (V) field.get(target);
        } catch (Exception e) {
            throw new RuntimeException(
                    "Field: " + fieldName + " not declared in " + target.getClass().getSimpleName()
            );
        }
    }

    @SuppressWarnings("unchecked")
    public static <V, T> V getFieldValue(T target, String fieldName, V defaultValue, Class<V> type) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return (V) field.get(target);
        } catch (Exception e) {
            log.error("Could not read field: " + fieldName + " in " + target.getClass().getSimpleName());
            return defaultValue;
        }
    }



}

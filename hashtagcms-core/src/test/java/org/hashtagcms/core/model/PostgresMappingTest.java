package org.hashtagcms.core.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Lob;
import org.springframework.data.jpa.repository.Query;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

/**
 * Regression tests for entity mappings that MySQL forgives and PostgreSQL does not (found when Chalgo ran the library on PostgreSQL, docs/LIBRARY-FIXES.md).
 * They need no database: they read the mappings.
 */
class PostgresMappingTest {

    private static List<Class<?>> entities() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
        List<Class<?>> out = new ArrayList<>();
        for (BeanDefinition bd : scanner.findCandidateComponents("org.hashtagcms.core.model")) {
            out.add(Class.forName(bd.getBeanClassName()));
        }
        assertFalse(out.isEmpty(), "no entities found");
        return out;
    }

    /** A {@code @Lob String} is read as a CLOB, which PostgreSQL serves only for large objects (oid): a {@code text} column fails with "Bad value for type long". */
    @Test
    void noStringFieldIsALob() throws Exception {
        List<String> bad = new ArrayList<>();
        for (Class<?> c : entities()) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getType() == String.class && f.isAnnotationPresent(Lob.class)) {
                    bad.add(c.getSimpleName() + "." + f.getName());
                }
            }
        }
        assertTrue(bad.isEmpty(), "use @JdbcTypeCode(SqlTypes.LONGVARCHAR) instead of @Lob on: " + bad);
    }

    /** site_props.platform_id is a bigint: binding a String to it fails on PostgreSQL ("bigint = character varying"). */
    @Test
    void sitePropPlatformIdIsANumber() throws Exception {
        assertEquals(Long.class, SiteProp.class.getDeclaredField("platformId").getType());
    }

    /** The pivot table and the log table have no deleted_at (and the pivot no timestamps at all): mapping them selects columns that do not exist. */
    @Test
    void tablesWithoutTimestampsDoNotInheritThem() {
        assertFalse(CrudTimeProp.class.isAssignableFrom(PlatformSite.class));
        assertFalse(CrudTimeProp.class.isAssignableFrom(CmsLog.class));
    }

    /** The festival flags are real booleans in PostgreSQL but 0/1 numbers in the entity. */
    @Test
    void festivalFlagsConvertToBoolean() throws Exception {
        for (String name : List.of("autoplay", "loop", "hover", "controls", "hideOnComplete")) {
            Convert convert = Festival.class.getDeclaredField(name).getAnnotation(Convert.class);
            assertNotNull(convert, name);
            assertEquals(IntegerBooleanConverter.class, convert.converter());
        }
        IntegerBooleanConverter c = new IntegerBooleanConverter();
        assertEquals(Boolean.TRUE, c.convertToDatabaseColumn(1));
        assertEquals(Boolean.FALSE, c.convertToDatabaseColumn(0));
        assertEquals(1, c.convertToEntityAttribute(true));
        assertEquals(0, c.convertToEntityAttribute(false));
    }

    /**
     * MySQL backticks inside a native query ({@code mp.`group`}) are a syntax error on PostgreSQL. A reserved column is quoted in the entity mapping
     * ({@code @Column(name = "`group`")}), which Hibernate translates for each database; a native query avoids naming it ({@code select mp.*}).
     */
    @Test
    void noRepositoryQueryUsesMysqlBackticks() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(org.springframework.beans.factory.annotation.AnnotatedBeanDefinition bd) {
                return bd.getMetadata().isInterface();
            }
        };
        scanner.addIncludeFilter((reader, factory) -> reader.getClassMetadata().isInterface());
        List<String> bad = new ArrayList<>();
        for (BeanDefinition bd : scanner.findCandidateComponents("org.hashtagcms.core.repo")) {
            Class<?> c = Class.forName(bd.getBeanClassName());
            for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                Query q = m.getAnnotation(Query.class);
                if (q != null && q.value().contains("`")) {
                    bad.add(c.getSimpleName() + "." + m.getName());
                }
            }
        }
        assertTrue(bad.isEmpty(), "native queries with MySQL backticks: " + bad);
    }
}

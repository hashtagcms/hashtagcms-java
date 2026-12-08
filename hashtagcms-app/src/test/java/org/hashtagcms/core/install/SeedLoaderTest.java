package org.hashtagcms.core.install;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SeedLoaderTest {

    @Test
    void coercesJsonValuesToColumnTypes() {
        assertEquals(1, SeedLoader.coerce(true, Types.SMALLINT));
        assertEquals(0, SeedLoader.coerce("0", Types.SMALLINT));
        assertEquals(5L, SeedLoader.coerce(5, Types.BIGINT));
        assertEquals(true, SeedLoader.coerce(1, Types.BOOLEAN));
        assertEquals(new BigDecimal("1.5"), SeedLoader.coerce(1.5, Types.DECIMAL));
        assertEquals(Timestamp.valueOf("2024-02-03 04:05:06"),
                SeedLoader.coerce("2024-02-03 04:05:06", Types.TIMESTAMP));
        assertEquals(Timestamp.valueOf("2024-02-03 04:05:06"),
                SeedLoader.coerce("2024-02-03T04:05:06", Types.TIMESTAMP));
        assertNull(SeedLoader.coerce("0000-00-00 00:00:00", Types.TIMESTAMP));
        assertEquals("42", SeedLoader.coerce(42, Types.VARCHAR));
        assertEquals("{\"a\":1}", SeedLoader.coerce(Map.of("a", 1), Types.LONGVARCHAR));
        assertNull(SeedLoader.coerce(null, Types.INTEGER));
    }

    @Test
    void totalsCountSeededSkippedAndFailedTables() {
        Map<String, Integer> t = SeedLoader.totals(List.of(
                new SeedLoader.TableResult("a", 3, false, null),
                new SeedLoader.TableResult("b", 0, true, null),
                new SeedLoader.TableResult("c", 0, false, "boom"),
                new SeedLoader.TableResult("d", 2, false, null)));
        assertEquals(2, t.get("seededTables"));
        assertEquals(1, t.get("skippedTables"));
        assertEquals(1, t.get("failedTables"));
        assertEquals(5, t.get("totalRows"));
    }
}

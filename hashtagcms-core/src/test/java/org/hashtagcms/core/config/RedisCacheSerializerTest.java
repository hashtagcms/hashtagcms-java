package org.hashtagcms.core.config;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.nio.ByteBuffer;
import java.sql.Timestamp;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Values cached in Redis come back: JPA date columns are java.sql.Timestamp. */
class RedisCacheSerializerTest {

    @Test
    void timestampsRoundTrip() {
        RedisSerializationContext.SerializationPair<Object> values =
                new EnabledCacheConfig().cacheConfiguration().getValueSerializationPair();
        Map<String, Object> row = new HashMap<>();
        Timestamp at = Timestamp.valueOf("2026-12-08 09:00:00");
        row.put("updatedAt", at);
        ByteBuffer written = values.write(row);
        Object read = values.read(written);
        assertThat(read).isInstanceOf(Map.class);
        assertThat(((Map<?, ?>) read).get("updatedAt")).isEqualTo(at);
    }
}

package org.hashtagcms.core.config;

import org.hashtagcms.core.model.CMSPermission;
import org.hashtagcms.core.model.SiteLang;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.nio.ByteBuffer;
import java.sql.Timestamp;
import java.util.HashMap;
import java.util.List;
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

    /** @JsonUnwrapped composite ids are written without @class and must read back the same way. */
    @Test
    void unwrappedCompositeIdsRoundTrip() {
        RedisSerializationContext.SerializationPair<Object> values =
                new EnabledCacheConfig().cacheConfiguration().getValueSerializationPair();
        SiteLang.SiteLangId id = new SiteLang.SiteLangId();
        id.setSiteId(1L);
        id.setLangId(2L);
        SiteLang siteLang = new SiteLang();
        siteLang.setSiteLangId(id);

        Object read = values.read(values.write(new java.util.ArrayList<>(List.of(siteLang))));
        assertThat(read).isInstanceOf(List.class);
        SiteLang back = (SiteLang) ((List<?>) read).get(0);
        assertThat(back.getSiteLangId().getSiteId()).isEqualTo(1L);
        assertThat(back.getSiteLangId().getLangId()).isEqualTo(2L);

        Object perm = values.read(values.write(new CMSPermission()));
        assertThat(perm).isInstanceOf(CMSPermission.class);
    }
}

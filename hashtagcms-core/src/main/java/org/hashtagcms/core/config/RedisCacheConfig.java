package org.hashtagcms.core.config;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import tools.jackson.databind.DefaultTyping;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.datatype.hibernate7.Hibernate7Module;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

@Configuration
@ConditionalOnProperty(name = "htcms.cache.disable-default-config", havingValue = "false", matchIfMissing = true)
@ConditionalOnProperty(name = "htcms.cache.enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnProperty(name = "spring.cache.type", havingValue = "redis", matchIfMissing = true)
class EnabledCacheConfig {

    @Bean
    public RedisCacheConfiguration cacheConfiguration() {
        return RedisCacheConfiguration.defaultCacheConfig()
            .disableCachingNullValues()
            .serializeKeysWith(
                RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer())
            )
            .serializeValuesWith(
                    RedisSerializationContext.SerializationPair.fromSerializer(
                            new GenericJacksonJsonRedisSerializer(cacheObjectMapper()))
            );
    }

    /**
     * ObjectMapper for Redis cache values. The CMS caches JPA entities (and DTOs that
     * embed them), which brings two Jackson hazards that the default mapper can't handle:
     *
     * <ul>
     *   <li><b>Hibernate lazy collections/proxies</b> ({@code PersistentBag}, lazy
     *       {@code @ManyToOne}) — the {@link Hibernate7Module} serializes initialized
     *       collections as plain arrays and leaves uninitialized ones out instead of
     *       emitting an un-deserializable {@code PersistentBag} or hitting a
     *       {@code LazyInitializationException}.</li>
     *   <li><b>{@code @JsonUnwrapped} composite ids</b> (e.g. {@code SiteLang.siteLangId})
     *       — default typing cannot write a type id onto an unwrapped property, which threw
     *       {@code FAIL_ON_UNWRAPPED_TYPE_IDENTIFIERS}. Disabling that feature makes Jackson
     *       serialize the unwrapped id without a type id, and each embedded-id class carries
     *       {@code @JsonTypeInfo(use = NONE)} so reading it back doesn't expect one either.</li>
     * </ul>
     *
     * <p>Default typing ({@code @class}) is activated to match
     * {@link GenericJacksonJsonRedisSerializer}, so heterogeneous cached types round-trip.</p>
     */
    private ObjectMapper cacheObjectMapper() {
        // Hibernate-aware serialization: don't force lazy loading; skip unloaded relations.
        Hibernate7Module hibernateModule = new Hibernate7Module();
        hibernateModule.disable(Hibernate7Module.Feature.FORCE_LAZY_LOADING);
        hibernateModule.enable(Hibernate7Module.Feature.REPLACE_PERSISTENT_COLLECTIONS);

        return JsonMapper.builder()
                // Serialize whatever the entity exposes via fields (matches how the API renders).
                .changeDefaultVisibility(vc -> vc
                        .withVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE)
                        .withVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY))
                .addModule(hibernateModule)
                // @JsonUnwrapped composite ids can't carry a type id — serialize without one.
                .disable(SerializationFeature.FAIL_ON_UNWRAPPED_TYPE_IDENTIFIERS)
                .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                // Write @class type info so heterogeneous cached values deserialize to the right
                // type. The validator's allow-list is scoped to this app's own classes plus the
                // JDK types entities actually carry — NOT Object.class, which would allow every
                // class on the classpath and reopen the deserialization gadget-chain risk.
                .activateDefaultTyping(
                        BasicPolymorphicTypeValidator.builder()
                                .allowIfSubType("org.hashtagcms.")
                                .allowIfSubType("java.util.")
                                .allowIfSubType("java.time.")
                                .allowIfSubType("java.lang.")
                                // JPA hands back java.sql.Timestamp / Date for date columns.
                                .allowIfSubType("java.sql.Timestamp")
                                .allowIfSubType("java.sql.Date")
                                .allowIfSubType("java.sql.Time")
                                .build(),
                        DefaultTyping.NON_FINAL,
                        JsonTypeInfo.As.PROPERTY)
                .build();
    }
}

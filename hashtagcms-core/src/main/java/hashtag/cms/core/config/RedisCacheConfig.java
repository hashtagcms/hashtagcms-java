package hashtag.cms.core.config;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.datatype.hibernate6.Hibernate6Module;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

@Configuration
@ConditionalOnProperty(name = "disable.default.cache.config", havingValue = "false", matchIfMissing = true)
@ConditionalOnProperty(name = "cache.enabled", havingValue = "true", matchIfMissing = true)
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
                            new GenericJackson2JsonRedisSerializer(cacheObjectMapper()))
            );
    }

    /**
     * ObjectMapper for Redis cache values. The CMS caches JPA entities (and DTOs that
     * embed them), which brings two Jackson hazards that the default mapper can't handle:
     *
     * <ul>
     *   <li><b>Hibernate lazy collections/proxies</b> ({@code PersistentBag}, lazy
     *       {@code @ManyToOne}) — the {@link Hibernate6Module} serializes initialized
     *       collections as plain arrays and leaves uninitialized ones out instead of
     *       emitting an un-deserializable {@code PersistentBag} or hitting a
     *       {@code LazyInitializationException}.</li>
     *   <li><b>{@code @JsonUnwrapped} composite ids</b> (e.g. {@code SiteLang.siteLangId})
     *       — default typing cannot write a type id onto an unwrapped property, which threw
     *       {@code FAIL_ON_UNWRAPPED_TYPE_IDENTIFIERS}. Disabling that feature makes Jackson
     *       serialize the unwrapped id without a type id; it deserializes fine because the
     *       embedded-id type is concrete.</li>
     * </ul>
     *
     * <p>Default typing ({@code @class}) is activated to match
     * {@link GenericJackson2JsonRedisSerializer}, so heterogeneous cached types round-trip.</p>
     */
    private ObjectMapper cacheObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();

        // Serialize whatever the entity exposes via fields (matches how the API renders).
        mapper.setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE);
        mapper.setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);

        // Hibernate-aware serialization: don't force lazy loading; skip unloaded relations.
        Hibernate6Module hibernateModule = new Hibernate6Module();
        hibernateModule.disable(Hibernate6Module.Feature.FORCE_LAZY_LOADING);
        hibernateModule.enable(Hibernate6Module.Feature.REPLACE_PERSISTENT_COLLECTIONS);
        mapper.registerModule(hibernateModule);

        // @JsonUnwrapped composite ids can't carry a type id — serialize without one.
        mapper.configure(SerializationFeature.FAIL_ON_UNWRAPPED_TYPE_IDENTIFIERS, false);
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

        // Write @class type info so heterogeneous cached values deserialize to the right type
        // (same contract GenericJackson2JsonRedisSerializer uses by default). The validator's
        // allow-list is scoped to this app's own classes plus the handful of JDK types entities
        // actually carry (collections, dates, boxed primitives) — NOT Object.class, which would
        // allow every class on the classpath and reopen the deserialization gadget-chain risk
        // default typing exists to guard against.
        mapper.activateDefaultTyping(
                BasicPolymorphicTypeValidator.builder()
                        .allowIfSubType("hashtag.cms.")
                        .allowIfSubType("java.util.")
                        .allowIfSubType("java.time.")
                        .allowIfSubType("java.lang.")
                        .build(),
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY);

        return mapper;
    }
}

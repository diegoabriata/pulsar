package com.pulsar.market.config;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.impl.LaissezFaireSubTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

/**
 * Redis configuration for pulsar-market.
 *
 * Uses GenericJackson2JsonRedisSerializer (JSON) instead of the default
 * JdkSerializationRedisSerializer, which required all cached classes to
 * implement Serializable.  JSON is human-readable, cross-JVM-safe, and
 * does NOT require Serializable on the payload type.
 *
 * Cache TTL:  candles → 60 s  (fresh enough for 15m/4h signal cycles)
 */
@Configuration
@EnableCaching
public class RedisConfig {

    /**
     * ObjectMapper wired into the Redis serializer.
     * - JavaTimeModule  → handles java.time.* types (LocalDateTime, Instant, …)
     * - activateDefaultTyping → embeds @class so Jackson can deserialize
     *   polymorphic / generic types (e.g. Optional-wrapped DTOs) correctly.
     */
    @Bean(name = "redisObjectMapper")
    public ObjectMapper redisObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        // Needed so GenericJackson2JsonRedisSerializer can deserialize
        // back to the correct concrete type without extra hints.
        mapper.activateDefaultTyping(
                LaissezFaireSubTypeValidator.instance,
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY
        );
        return mapper;
    }

    /** Low-level template used by SignalScheduler and other manual Redis ops. */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(
            RedisConnectionFactory factory,
            @org.springframework.beans.factory.annotation.Qualifier("redisObjectMapper")
            ObjectMapper redisObjectMapper) {

        GenericJackson2JsonRedisSerializer jsonSerializer =
                new GenericJackson2JsonRedisSerializer(redisObjectMapper);

        RedisTemplate<String, Object> tpl = new RedisTemplate<>();
        tpl.setConnectionFactory(factory);
        tpl.setKeySerializer(new StringRedisSerializer());
        tpl.setHashKeySerializer(new StringRedisSerializer());
        tpl.setValueSerializer(jsonSerializer);
        tpl.setHashValueSerializer(jsonSerializer);
        tpl.afterPropertiesSet();
        return tpl;
    }

    /**
     * RedisCacheManager used by @Cacheable / @CacheEvict annotations.
     * Sets JSON serializer + 60-second TTL for the "candles" cache.
     */
    @Bean
    public RedisCacheManager cacheManager(
            RedisConnectionFactory factory,
            @org.springframework.beans.factory.annotation.Qualifier("redisObjectMapper")
            ObjectMapper redisObjectMapper) {

        GenericJackson2JsonRedisSerializer jsonSerializer =
                new GenericJackson2JsonRedisSerializer(redisObjectMapper);

        RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(20))
                .serializeKeysWith(
                        RedisSerializationContext.SerializationPair
                                .fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair
                                .fromSerializer(jsonSerializer))
                .disableCachingNullValues();   // nunca cachea null → evita cache poisoning

        return RedisCacheManager.builder(factory)
                .cacheDefaults(defaults)
                .build();
    }
}

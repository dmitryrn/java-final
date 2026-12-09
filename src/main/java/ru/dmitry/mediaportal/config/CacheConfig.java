package ru.dmitry.mediaportal.config;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.springframework.cache.CacheManager;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Configuration
@EnableCaching(order = 0)
public class CacheConfig implements CachingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
                if (!(exception instanceof CallNotPermittedException)) {
                    log.warn("Cache read failed for {}: {}", key, exception.toString());
                }
            }

            @Override
            public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
                if (!(exception instanceof CallNotPermittedException)) {
                    log.warn("Cache write failed for {}: {}", key, exception.toString());
                }
            }

            @Override
            public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
                log.warn("Cache eviction failed for {}; cached data may be stale: {}", key, exception.toString());
            }

            @Override
            public void handleCacheClearError(RuntimeException exception, Cache cache) {
                log.warn("Cache clear failed; cached data may be stale: {}", exception.toString());
            }
        };
    }

    @Bean
    CircuitBreaker cacheCircuitBreaker() {
        var configuration = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .permittedNumberOfCallsInHalfOpenState(1)
                .ignoreException(exception -> !(exception instanceof RedisConnectionFailureException
                        || exception instanceof RedisSystemException || exception instanceof QueryTimeoutException))
                .build();
        var breaker = CircuitBreaker.of("redis-cache", configuration);
        breaker.getEventPublisher().onStateTransition(event ->
                log.warn("Redis cache circuit breaker: {}", event.getStateTransition()));
        return breaker;
    }

    @Bean
    CacheManager cacheManager(@Qualifier("cacheRedisConnectionFactory") RedisConnectionFactory connectionFactory,
                              CircuitBreaker cacheCircuitBreaker) {
        RedisCacheConfiguration configuration = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .disableCachingNullValues()
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(RedisSerializer.json()));

        var delegate = RedisCacheManager.builder(RedisCacheWriter.create(connectionFactory,
                        configurer -> configurer.immediateWrites()))
                .cacheDefaults(configuration)
                .build();
        delegate.afterPropertiesSet();
        var caches = new ConcurrentHashMap<String, Cache>();
        return new CacheManager() {
            @Override
            public Cache getCache(String name) {
                var cache = delegate.getCache(name);
                return cache == null ? null : caches.computeIfAbsent(name,
                        ignored -> new CircuitBreakingCache(cache, cacheCircuitBreaker));
            }

            @Override
            public java.util.Collection<String> getCacheNames() {
                return delegate.getCacheNames();
            }
        };
    }
}

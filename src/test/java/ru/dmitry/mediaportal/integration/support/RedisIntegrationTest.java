package ru.dmitry.mediaportal.integration.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.utility.DockerImageName;

public abstract class RedisIntegrationTest extends IntegrationTest {
    @Container
    protected static final GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:8-alpine"))
            .withExposedPorts(6379);

    @Container
    protected static final GenericContainer<?> analyticsRedis = new GenericContainer<>(DockerImageName.parse("redis:8-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.data.redis.host", redis::getHost);
        properties.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        properties.add("app.analytics.redis.host", analyticsRedis::getHost);
        properties.add("app.analytics.redis.port", () -> analyticsRedis.getMappedPort(6379));
    }

    @Autowired
    @Qualifier("cacheRedisTemplate")
    protected StringRedisTemplate redisTemplate;

    @Autowired
    @Qualifier("analyticsRedisTemplate")
    protected StringRedisTemplate analyticsRedisTemplate;

    @BeforeEach
    void clearRedis() {
        try (var connection = redisTemplate.getConnectionFactory().getConnection()) {
            connection.serverCommands().flushDb();
        }
        try (var connection = analyticsRedisTemplate.getConnectionFactory().getConnection()) {
            connection.serverCommands().flushDb();
        }
    }
}

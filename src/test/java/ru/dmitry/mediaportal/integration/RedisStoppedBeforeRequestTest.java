package ru.dmitry.mediaportal.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.utility.DockerImageName;
import ru.dmitry.mediaportal.integration.support.ContentFixture;
import ru.dmitry.mediaportal.integration.support.IntegrationTest;
import ru.dmitry.mediaportal.service.JwtService;

import static org.assertj.core.api.Assertions.assertThat;

class RedisStoppedBeforeRequestTest extends IntegrationTest {
    @Container
    static final GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:8-alpine"))
            .withExposedPorts(6379);

    @Container
    static final GenericContainer<?> analyticsRedis = new GenericContainer<>(DockerImageName.parse("redis:8-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.data.redis.host", redis::getHost);
        properties.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        properties.add("app.analytics.redis.host", analyticsRedis::getHost);
        properties.add("app.analytics.redis.port", () -> analyticsRedis.getMappedPort(6379));
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JwtService jwtService;

    private ContentFixture content;

    @BeforeEach
    void setUp() {
        content = new ContentFixture(jdbc);
        content.clear();
        if (redis.isRunning()) {
            redis.stop();
        }
        if (analyticsRedis.isRunning()) {
            analyticsRedis.stop();
        }
    }

    @AfterEach
    void cleanUp() {
        content.clear();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("ru.dmitry.mediaportal.integration.RedisRouteCases#routes")
    void handlesRequest(RedisRouteCases.RouteCase route) throws Exception {
        var cases = new RedisRouteCases(jdbc, users, jwtService);
        cases.check(route, this::requestJson);
    }
}

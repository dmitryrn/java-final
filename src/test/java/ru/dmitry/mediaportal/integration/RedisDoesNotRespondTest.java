package ru.dmitry.mediaportal.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.skyscreamer.jsonassert.JSONAssert;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.utility.DockerImageName;
import ru.dmitry.mediaportal.integration.support.ContentFixture;
import ru.dmitry.mediaportal.integration.support.IntegrationTest;
import ru.dmitry.mediaportal.service.JwtService;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static ru.dmitry.mediaportal.integration.support.JsonComparators.ERROR_COMPARATOR;

@TestPropertySource(locations = "file:src/main/resources/application.properties")
class RedisDoesNotRespondTest extends IntegrationTest {
    @Container
    static final GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:8-alpine"))
            .withExposedPorts(6379)
            .withCommand("sh", "-c", "while true; do redis-server --save '' --appendonly no; done");

    @Container
    static final GenericContainer<?> analyticsRedis = new GenericContainer<>(DockerImageName.parse("redis:8-alpine"))
            .withExposedPorts(6379)
            .withCommand("sh", "-c", "while true; do redis-server --save '' --appendonly no; done");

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

    @Autowired
    @Qualifier("cacheRedisTemplate")
    private StringRedisTemplate redisTemplate;

    @Autowired
    @Qualifier("analyticsRedisTemplate")
    private StringRedisTemplate analyticsRedisTemplate;

    @BeforeEach
    void setUp() throws Exception {
        content = new ContentFixture(jdbc);
        content.clear();
        try (var connection = redisTemplate.getConnectionFactory().getConnection()) {
            assertThat(connection.ping()).isEqualTo("PONG");
        }
        try (var connection = analyticsRedisTemplate.getConnectionFactory().getConnection()) {
            assertThat(connection.ping()).isEqualTo("PONG");
        }
        // a pause for one year, this means it's paused forever
        assertThat(redis.execInContainer("redis-cli", "CLIENT", "PAUSE", "31536000000").getStdout().trim())
                .isEqualTo("OK");
        assertThat(analyticsRedis.execInContainer("redis-cli", "CLIENT", "PAUSE", "31536000000").getStdout().trim())
                .isEqualTo("OK");
    }

    @AfterEach
    void cleanUp() throws Exception {
        restartRedis(redis, redisTemplate);
        restartRedis(analyticsRedis, analyticsRedisTemplate);

        content.clear();
    }

    private void restartRedis(GenericContainer<?> container, StringRedisTemplate template) throws Exception {
        ((LettuceConnectionFactory) template.getConnectionFactory()).resetConnection();

        var stopped = container.execInContainer("sh", "-c", "kill -9 $(pidof redis-server)");
        assertThat(stopped.getExitCode()).isZero();

        await().atMost(Duration.ofSeconds(10)).ignoreExceptions().untilAsserted(() -> {
            try (var connection = template.getConnectionFactory().getConnection()) {
                assertThat(connection.ping()).isEqualTo("PONG");
            }
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("ru.dmitry.mediaportal.integration.RedisRouteCases#routes")
    void handlesRequest(RedisRouteCases.RouteCase route) throws Exception {
        var cases = new RedisRouteCases(jdbc, users, jwtService);
        cases.check(route, this::requestJson);
    }

    @Test
    void bypassesCacheAfterFailuresAndRecovers() throws Exception {
        var path = "/api/content/00000000-0000-0000-0000-000000000099";
        for (int i = 0; i < 5; i++) {
            var response = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> get(path));
            assertThat(response.statusCode()).isEqualTo(404);
            JSONAssert.assertEquals("""
                    {"timestamp":"dynamic","status":404,"error":"Not Found",
                     "message":"Content not found: 00000000-0000-0000-0000-000000000099",
                     "path":"/api/content/00000000-0000-0000-0000-000000000099"}
                    """, response.body(), ERROR_COMPARATOR);
        }
        assertThat(cacheCircuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        var response = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> get(path));
        assertThat(response.statusCode()).isEqualTo(404);
        JSONAssert.assertEquals("""
                {"timestamp":"dynamic","status":404,"error":"Not Found",
                 "message":"Content not found: 00000000-0000-0000-0000-000000000099",
                 "path":"/api/content/00000000-0000-0000-0000-000000000099"}
                """, response.body(), ERROR_COMPARATOR);
        assertThat(cacheCircuitBreaker.getMetrics().getNumberOfNotPermittedCalls()).isGreaterThanOrEqualTo(1);
        assertThat(content.allContent()).isEmpty();
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();

        restartRedis(redis, redisTemplate);
        await().atMost(Duration.ofSeconds(15)).pollInterval(Duration.ofMillis(200)).untilAsserted(() -> {
            var recovered = get(path);
            assertThat(recovered.statusCode()).isEqualTo(404);
            JSONAssert.assertEquals("""
                    {"timestamp":"dynamic","status":404,"error":"Not Found",
                     "message":"Content not found: 00000000-0000-0000-0000-000000000099",
                     "path":"/api/content/00000000-0000-0000-0000-000000000099"}
                    """, recovered.body(), ERROR_COMPARATOR);
            assertThat(cacheCircuitBreaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        });
        assertThat(content.allContent()).isEmpty();
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();
    }
}

package ru.dmitry.mediaportal.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import ru.dmitry.mediaportal.integration.support.ContentFixture;
import ru.dmitry.mediaportal.integration.support.RedisIntegrationTest;

import java.util.UUID;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@TestPropertySource(locations = "file:src/main/resources/application.properties")
class RedisIsolationTest extends RedisIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    private ContentFixture content;

    @BeforeEach
    void setUp() {
        content = new ContentFixture(jdbc);
        content.clear();
    }

    @AfterEach
    void cleanUp() {
        content.clear();
    }

    @Test
    void analyticsWorksWhileCacheCircuitBreakerIsOpen() throws Exception {
        var id = UUID.fromString("00000000-0000-0000-0000-000000000001");
        var article = content.seedArticle(id);
        assertThat(redis.execInContainer("redis-cli", "CLIENT", "PAUSE", "10000").getStdout().trim()).isEqualTo("OK");

        try {
            for (int i = 0; i < 5; i++) {
                var response = get("/api/content/" + id);
                assertThat(response.statusCode()).isEqualTo(200);
                JSONAssert.assertEquals("""
                        {"id":"00000000-0000-0000-0000-000000000001","type":"ARTICLE","title":"Article",
                         "text":"Article text","author":"Author","publicationDate":"2026-01-01","url":null,
                         "audioUrl":null,"durationSeconds":null,"episodes":[],
                         "createdAt":"2026-01-01T10:00:00Z","updatedAt":"2026-01-01T10:00:00Z"}
                        """, response.body(), JSONCompareMode.STRICT);
            }
            assertThat(cacheCircuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

            var response = postJson("/api/content/" + id + "/views", "");
            assertThat(response.statusCode()).isEqualTo(200);
            JSONAssert.assertEquals("""
                    {"contentId":"00000000-0000-0000-0000-000000000001","totalViews":1}
                    """, response.body(), JSONCompareMode.STRICT);
            assertThat(analyticsRedisTemplate.opsForValue().get("content:views:total:" + id)).isEqualTo("1");
            assertThat(content.allContent()).containsExactly(article);
            assertThat(content.allEpisodes()).isEmpty();
            assertThat(users.findAll()).isEmpty();
        } finally {
            assertThat(redis.execInContainer("redis-cli", "PING").getStdout().trim()).isEqualTo("PONG");
        }
    }

    @Test
    void analyticsWorksWhileCacheRedisIsPaused() throws Exception {
        var id = UUID.fromString("00000000-0000-0000-0000-000000000001");
        var article = content.seedArticle(id);
        assertThat(redis.execInContainer("redis-cli", "CLIENT", "PAUSE", "3000").getStdout().trim()).isEqualTo("OK");

        var response = postJson("/api/content/" + id + "/views", "");

        assertThat(response.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals("""
                {"contentId":"00000000-0000-0000-0000-000000000001","totalViews":1}
                """, response.body(), JSONCompareMode.STRICT);
        assertThat(analyticsRedisTemplate.opsForValue().get("content:views:total:" + id)).isEqualTo("1");
        assertThat(analyticsRedisTemplate.keys("content:popular:*")).hasSize(1);
        assertThat(content.allContent()).containsExactly(article);
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();
        assertThat(redis.execInContainer("redis-cli", "PING").getStdout().trim()).isEqualTo("PONG");
    }

    @Test
    void cacheWorksWhileAnalyticsRedisIsPaused() throws Exception {
        var id = UUID.fromString("00000000-0000-0000-0000-000000000001");
        var article = content.seedArticle(id);
        assertThat(analyticsRedis.execInContainer("redis-cli", "CLIENT", "PAUSE", "3000").getStdout().trim())
                .isEqualTo("OK");

        var response = get("/api/content/" + id);

        assertThat(response.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals("""
                {"id":"00000000-0000-0000-0000-000000000001","type":"ARTICLE","title":"Article",
                 "text":"Article text","author":"Author","publicationDate":"2026-01-01","url":null,
                 "audioUrl":null,"durationSeconds":null,"episodes":[],
                 "createdAt":"2026-01-01T10:00:00Z","updatedAt":"2026-01-01T10:00:00Z"}
                """, response.body(), JSONCompareMode.STRICT);
        await().atMost(Duration.ofSeconds(1))
                .untilAsserted(() -> assertThat(redisTemplate.keys("*")).containsExactly("content::" + id));
        assertThat(content.allContent()).containsExactly(article);
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();
        assertThat(analyticsRedis.execInContainer("redis-cli", "PING").getStdout().trim()).isEqualTo("PONG");
    }
}

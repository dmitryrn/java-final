package ru.dmitry.mediaportal.integration;

import ru.dmitry.mediaportal.integration.support.ContentFixture;
import ru.dmitry.mediaportal.integration.support.RedisIntegrationTest;
import ru.dmitry.mediaportal.service.JwtService;
import ru.dmitry.mediaportal.service.AnalyticsService;
import ru.dmitry.mediaportal.service.ContentService;
import org.json.JSONObject;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.aop.framework.Advised;
import org.springframework.cache.interceptor.CacheInterceptor;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static ru.dmitry.mediaportal.integration.support.JsonComparators.ERROR_COMPARATOR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.atLeastOnce;

class ContentRoutesTest extends RedisIntegrationTest {
    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID OTHER_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID MISSING_ID = UUID.fromString("00000000-0000-0000-0000-000000000099");
    private static final String ARTICLE = """
            {"id":"00000000-0000-0000-0000-000000000001","type":"ARTICLE","title":"Article",
             "text":"Article text","author":"Author","publicationDate":"2026-01-01","url":null,
             "audioUrl":null,"durationSeconds":null,"episodes":[],
             "createdAt":"2026-01-01T10:00:00Z","updatedAt":"2026-01-01T10:00:00Z"}
            """;
    private static final String VIDEO = """
            {"id":"00000000-0000-0000-0000-000000000002","type":"VIDEO","title":"Video",
             "text":null,"author":null,"publicationDate":null,"url":"https://example.com/video",
             "audioUrl":null,"durationSeconds":120,"episodes":[],
             "createdAt":"2026-01-01T11:00:00Z","updatedAt":"2026-01-01T11:00:00Z"}
            """;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ContentService contentService;

    @MockitoSpyBean
    private AnalyticsService analyticsService;

    @MockitoSpyBean
    @Qualifier("cacheRedisConnectionFactory")
    private LettuceConnectionFactory redisConnectionFactory;

    @MockitoSpyBean
    @Qualifier("analyticsRedisConnectionFactory")
    private LettuceConnectionFactory analyticsRedisConnectionFactory;

    private ContentFixture content;

    @BeforeEach
    void setUpContent() {
        content = new ContentFixture(jdbc);
        content.clear();
    }

    @AfterEach
    void cleanContent() {
        content.clear();
    }

    @Test
    void retrievesArticleAndCachesIt() throws Exception {
        var article = content.seedArticle(ID);

        var first = get("/api/content/" + ID);
        var second = get("/api/content/" + ID);

        assertThat(first.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(ARTICLE, first.body(), JSONCompareMode.STRICT);
        assertThat(second.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(ARTICLE, second.body(), JSONCompareMode.STRICT);

        assertThat(redisTemplate.keys("*")).containsExactly("content::" + ID);
        assertThat(redisTemplate.getExpire("content::" + ID, TimeUnit.SECONDS)).isBetween(540L, 600L);
        assertThat(content.allContent()).containsExactly(article);
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();
    }

    @Test
    void retrievesArticleWhenRedisIsUnavailable() throws Exception {
        var article = content.seedArticle(ID);
        failRedisConnections(redisConnectionFactory);

        try {
            var response = get("/api/content/" + ID);

            assertThat(response.statusCode()).isEqualTo(200);
            JSONAssert.assertEquals(ARTICLE, response.body(), JSONCompareMode.STRICT);

            assertThat(content.allContent()).containsExactly(article);
            assertThat(content.allEpisodes()).isEmpty();
            assertThat(users.findAll()).isEmpty();

            verify(redisConnectionFactory, atLeastOnce()).getConnection();
        } finally {
            reset(redisConnectionFactory);
        }
    }

    @Test
    void returnsNotFoundForMissingArticle() throws Exception {
        var response = get("/api/content/" + MISSING_ID);

        assertThat(response.statusCode()).isEqualTo(404);
        JSONAssert.assertEquals("""
                {"timestamp":"dynamic","status":404,"error":"Not Found",
                 "message":"Content not found: %s","path":"/api/content/%s"}
                """.formatted(MISSING_ID, MISSING_ID), response.body(), ERROR_COMPARATOR);

        assertThat(content.allContent()).isEmpty();
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(redisTemplate.keys("*")).isEmpty();
        assertThat(users.findAll()).isEmpty();
    }

    @Test
    void updatesArticleAndInvalidatesCache() throws Exception {
        var article = content.seedArticle(ID);
        var editor = users.seed("editor", "password123", "ADMIN");
        String token = jwtService.createToken("editor", "ADMIN");

        var before = get("/api/content/" + ID);
        assertThat(before.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(ARTICLE, before.body(), JSONCompareMode.STRICT);

        var response = requestJson("PUT", "/api/content/" + ID, """
                {"type":"ARTICLE","title":"Updated","text":"New text","author":"New author",
                 "publicationDate":"2026-02-01"}
                """, token);

        assertThat(response.statusCode()).isEqualTo(200);
        var actual = new JSONObject(response.body());
        Instant updatedAt = Instant.parse(actual.getString("updatedAt"));
        var expected = new JSONObject(ARTICLE);
        expected.put("title", "Updated");
        expected.put("text", "New text");
        expected.put("author", "New author");
        expected.put("publicationDate", "2026-02-01");
        expected.put("updatedAt", updatedAt.toString());
        JSONAssert.assertEquals(expected.toString(), response.body(), JSONCompareMode.STRICT);

        assertThat(redisTemplate.keys("*")).isEmpty();
        var rows = content.allContent();
        assertThat(rows).hasSize(1);
        var changed = new LinkedHashMap<>(article);
        changed.put("title", "Updated");
        changed.put("text", "New text");
        changed.put("author", "New author");
        changed.put("publication_date", java.sql.Date.valueOf("2026-02-01"));
        var storedTime = (java.sql.Timestamp) rows.getFirst().get("updated_at");
        assertThat(Duration.between(updatedAt, storedTime.toInstant()).abs())
                .isLessThanOrEqualTo(Duration.ofNanos(1_000));
        changed.put("updated_at", storedTime);
        assertThat(rows).containsExactly(changed);
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).containsExactly(editor);

        var after = get("/api/content/" + ID);
        assertThat(after.statusCode()).isEqualTo(200);
        expected.put("updatedAt", storedTime.toInstant().toString());
        JSONAssert.assertEquals(expected.toString(), after.body(), JSONCompareMode.STRICT);
    }

    @Test
    void updatesArticleWhenRedisIsUnavailable() throws Exception {
        var original = content.seedArticle(ID);
        var editor = users.seed("editor", "password123", "ADMIN");
        String token = jwtService.createToken("editor", "ADMIN");
        failRedisConnections(redisConnectionFactory);

        try {
            var response = requestJson("PUT", "/api/content/" + ID, """
                    {"type":"ARTICLE","title":"Updated","text":"New text","author":"New author",
                     "publicationDate":"2026-02-01"}
                    """, token);

            assertThat(response.statusCode()).isEqualTo(200);
            Instant updatedAt = Instant.parse(new JSONObject(response.body()).getString("updatedAt"));
            var expected = new JSONObject(ARTICLE);
            expected.put("title", "Updated");
            expected.put("text", "New text");
            expected.put("author", "New author");
            expected.put("publicationDate", "2026-02-01");
            expected.put("updatedAt", updatedAt.toString());
            JSONAssert.assertEquals(expected.toString(), response.body(), JSONCompareMode.STRICT);

            var rows = content.allContent();
            assertThat(rows).hasSize(1);

            var changed = new LinkedHashMap<>(original);
            changed.put("title", "Updated");
            changed.put("text", "New text");
            changed.put("author", "New author");
            changed.put("publication_date", java.sql.Date.valueOf("2026-02-01"));

            var storedTime = (java.sql.Timestamp) rows.getFirst().get("updated_at");
            assertThat(Duration.between(updatedAt, storedTime.toInstant()).abs())
                    .isLessThanOrEqualTo(Duration.ofNanos(1_000));

            changed.put("updated_at", storedTime);
            assertThat(rows).containsExactly(changed);
            assertThat(content.allEpisodes()).isEmpty();
            assertThat(users.findAll()).containsExactly(editor);

            verify(redisConnectionFactory, atLeastOnce()).getConnection();
        } finally {
            reset(redisConnectionFactory);
        }
    }

    @Test
    void deletesPodcastAndItsEpisodes() throws Exception {
        content.seedPodcast(ID);
        content.seedEpisode(ID);
        var editor = users.seed("editor", "password123", "ADMIN");

        var before = get("/api/content/" + ID);
        assertThat(before.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals("""
                {"id":"%s","type":"PODCAST","title":"Podcast","text":null,"author":null,
                 "publicationDate":null,"url":null,"audioUrl":"https://example.com/audio",
                 "durationSeconds":null,"episodes":[{"number":1,"title":"Episode","durationSeconds":60}],
                 "createdAt":"2026-01-01T12:00:00Z","updatedAt":"2026-01-01T12:00:00Z"}
                """.formatted(ID), before.body(), JSONCompareMode.STRICT);
        assertThat(redisTemplate.keys("*")).containsExactly("content::" + ID);

        var response = requestJson("DELETE", "/api/content/" + ID, "",
                jwtService.createToken("editor", "ADMIN"));

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.body()).isEmpty();

        assertThat(content.allContent()).isEmpty();
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).containsExactly(editor);
        assertThat(redisTemplate.keys("*")).isEmpty();
    }

    @Test
    void deletesArticleWhenRedisIsUnavailable() throws Exception {
        content.seedArticle(ID);
        var editor = users.seed("editor", "password123", "ADMIN");
        String token = jwtService.createToken("editor", "ADMIN");
        failRedisConnections(redisConnectionFactory);

        try {
            var response = requestJson("DELETE", "/api/content/" + ID, "", token);

            assertThat(response.statusCode()).isEqualTo(204);
            assertThat(response.body()).isEmpty();

            assertThat(content.allContent()).isEmpty();
            assertThat(content.allEpisodes()).isEmpty();
            assertThat(users.findAll()).containsExactly(editor);

            verify(redisConnectionFactory, atLeastOnce()).getConnection();
        } finally {
            reset(redisConnectionFactory);
        }
    }

    private void failRedisConnections(LettuceConnectionFactory connectionFactory) {
        reset(connectionFactory);
        doThrow(new RedisConnectionFailureException("Redis unavailable"))
                .when(connectionFactory).getConnection();
        doThrow(new RedisConnectionFailureException("Redis unavailable"))
                .when(connectionFactory).getReactiveConnection();
    }

    @Test
    void analyticsWorksWhenCacheRedisIsUnavailable() throws Exception {
        var article = content.seedArticle(ID);
        failRedisConnections(redisConnectionFactory);

        try {
            var response = postJson("/api/content/" + ID + "/views", "");

            assertThat(response.statusCode()).isEqualTo(200);
            JSONAssert.assertEquals("""
                    {"contentId":"%s","totalViews":1}
                    """.formatted(ID), response.body(), JSONCompareMode.STRICT);
            assertThat(analyticsRedisTemplate.opsForValue().get("content:views:total:" + ID)).isEqualTo("1");
            assertThat(content.allContent()).containsExactly(article);
            assertThat(content.allEpisodes()).isEmpty();
            assertThat(users.findAll()).isEmpty();
        } finally {
            reset(redisConnectionFactory);
        }
    }

    @Test
    void cacheWorksWhenAnalyticsRedisIsUnavailable() throws Exception {
        var article = content.seedArticle(ID);
        failRedisConnections(analyticsRedisConnectionFactory);

        try {
            var response = get("/api/content/" + ID);

            assertThat(response.statusCode()).isEqualTo(200);
            JSONAssert.assertEquals(ARTICLE, response.body(), JSONCompareMode.STRICT);
            assertThat(redisTemplate.keys("*")).containsExactly("content::" + ID);
            assertThat(content.allContent()).containsExactly(article);
            assertThat(content.allEpisodes()).isEmpty();
            assertThat(users.findAll()).isEmpty();
        } finally {
            reset(analyticsRedisConnectionFactory);
        }
    }

    @Test
    void countsViewsAndReturnsPopularityRanking() throws Exception {
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return invocation.callRealMethod();
        }).when(analyticsService).registerView(any());

        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return invocation.callRealMethod();
        }).when(analyticsService).topContent(anyInt());

        var article = content.seedArticle(ID);
        var video = content.seedVideo(OTHER_ID);

        var first = postJson("/api/content/" + ID + "/views", "");
        var existingRanking = analyticsRedisTemplate.keys("content:popular:*");
        assertThat(existingRanking).hasSize(1);
        analyticsRedisTemplate.expire(existingRanking.iterator().next(), Duration.ofSeconds(20));
        var second = postJson("/api/content/" + ID + "/views", "");
        var third = postJson("/api/content/" + OTHER_ID + "/views", "");

        assertThat(first.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals("""
                {"contentId":"%s","totalViews":1}
                """.formatted(ID), first.body(), JSONCompareMode.STRICT);
        assertThat(second.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals("""
                {"contentId":"%s","totalViews":2}
                """.formatted(ID), second.body(), JSONCompareMode.STRICT);
        assertThat(third.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals("""
                {"contentId":"%s","totalViews":1}
                """.formatted(OTHER_ID), third.body(), JSONCompareMode.STRICT);

        var ranking = get("/api/content/popular?limit=2");
        assertThat(ranking.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals("[{\"content\":" + ARTICLE + ",\"views\":2},{\"content\":"
                + VIDEO + ",\"views\":1}]", ranking.body(), JSONCompareMode.STRICT);

        var rankingKeys = analyticsRedisTemplate.keys("content:popular:*");
        assertThat(rankingKeys).hasSize(1);
        String rankingKey = rankingKeys.iterator().next();
        assertThat(rankingKey).matches("content:popular:\\d{10}");
        assertThat(analyticsRedisTemplate.getExpire(rankingKey, TimeUnit.SECONDS)).isBetween(7140L, 7200L);
        assertThat(analyticsRedisTemplate.opsForZSet().score(rankingKey, ID.toString())).isEqualTo(2.0);
        assertThat(analyticsRedisTemplate.opsForZSet().score(rankingKey, OTHER_ID.toString())).isEqualTo(1.0);
        assertThat(analyticsRedisTemplate.opsForZSet().size(rankingKey)).isEqualTo(2);
        assertThat(analyticsRedisTemplate.opsForValue().get("content:views:total:" + ID)).isEqualTo("2");
        assertThat(analyticsRedisTemplate.opsForValue().get("content:views:total:" + OTHER_ID)).isEqualTo("1");
        assertThat(analyticsRedisTemplate.getExpire("content:views:total:" + ID, TimeUnit.SECONDS)).isEqualTo(-1);
        assertThat(analyticsRedisTemplate.getExpire("content:views:total:" + OTHER_ID, TimeUnit.SECONDS)).isEqualTo(-1);
        assertThat(analyticsRedisTemplate.keys("*")).containsExactlyInAnyOrder(
                rankingKey, "content:views:total:" + ID, "content:views:total:" + OTHER_ID);
        assertThat(content.allContent()).containsExactlyInAnyOrder(article, video);
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();
    }

    @Test
    void viewDoesNotChangeCounterIfRankingHasWrongType() throws Exception {
        var article = content.seedArticle(ID);
        var counterKey = "content:views:total:" + ID;
        var rankingKey = "content:popular:" + ZonedDateTime.now(ZoneOffset.UTC)
                .format(DateTimeFormatter.ofPattern("yyyyMMddHH"));
        analyticsRedisTemplate.opsForValue().set(counterKey, "10");
        analyticsRedisTemplate.opsForValue().set(rankingKey, "wrong type");

        var response = postJson("/api/content/" + ID + "/views", "");

        assertThat(response.statusCode()).isEqualTo(500);
        JSONAssert.assertEquals("""
                {"timestamp":"dynamic","status":500,"error":"Internal Server Error",
                 "path":"/api/content/%s/views"}
                """.formatted(ID), response.body(), ERROR_COMPARATOR);
        assertThat(analyticsRedisTemplate.keys("*")).containsExactlyInAnyOrder(counterKey, rankingKey);
        assertThat(analyticsRedisTemplate.opsForValue().get(counterKey)).isEqualTo("10");
        assertThat(analyticsRedisTemplate.opsForValue().get(rankingKey)).isEqualTo("wrong type");
        assertThat(analyticsRedisTemplate.getExpire(counterKey, TimeUnit.SECONDS)).isEqualTo(-1);
        assertThat(analyticsRedisTemplate.getExpire(rankingKey, TimeUnit.SECONDS)).isEqualTo(-1);
        assertThat(content.allContent()).containsExactly(article);
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();
        assertThat(redisTemplate.keys("*")).isEmpty();
    }

    @Test
    void viewDoesNotChangeRankingIfCounterHasWrongType() throws Exception {
        var article = content.seedArticle(ID);
        var counterKey = "content:views:total:" + ID;
        var rankingKey = "content:popular:" + ZonedDateTime.now(ZoneOffset.UTC)
                .format(DateTimeFormatter.ofPattern("yyyyMMddHH"));
        analyticsRedisTemplate.opsForZSet().add(counterKey, "wrong type", 3);
        analyticsRedisTemplate.opsForZSet().add(rankingKey, ID.toString(), 4);
        analyticsRedisTemplate.expire(rankingKey, Duration.ofSeconds(600));

        var response = postJson("/api/content/" + ID + "/views", "");

        assertThat(response.statusCode()).isEqualTo(500);
        JSONAssert.assertEquals("""
                {"timestamp":"dynamic","status":500,"error":"Internal Server Error",
                 "path":"/api/content/%s/views"}
                """.formatted(ID), response.body(), ERROR_COMPARATOR);
        assertThat(analyticsRedisTemplate.keys("*")).containsExactlyInAnyOrder(counterKey, rankingKey);
        assertThat(analyticsRedisTemplate.opsForZSet().size(counterKey)).isEqualTo(1);
        assertThat(analyticsRedisTemplate.opsForZSet().score(counterKey, "wrong type")).isEqualTo(3.0);
        assertThat(analyticsRedisTemplate.getExpire(counterKey, TimeUnit.SECONDS)).isEqualTo(-1);
        assertThat(analyticsRedisTemplate.opsForZSet().size(rankingKey)).isEqualTo(1);
        assertThat(analyticsRedisTemplate.opsForZSet().score(rankingKey, ID.toString())).isEqualTo(4.0);
        assertThat(analyticsRedisTemplate.getExpire(rankingKey, TimeUnit.SECONDS)).isBetween(570L, 600L);
        assertThat(content.allContent()).containsExactly(article);
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();
        assertThat(redisTemplate.keys("*")).isEmpty();
    }

    @Test
    void concurrentViewsUpdateCounterAndRanking() throws Exception {
        var article = content.seedArticle(ID);
        try (var executor = Executors.newFixedThreadPool(10)) {
            var requests = IntStream.range(0, 10)
                    .<java.util.concurrent.Callable<java.net.http.HttpResponse<String>>>mapToObj(
                            ignored -> () -> postJson("/api/content/" + ID + "/views", ""))
                    .toList();
            var results = executor.invokeAll(requests);
            var counts = new java.util.HashSet<Long>();

            for (var result : results) {
                var response = result.get();
                assertThat(response.statusCode()).isEqualTo(200);
                long total = new JSONObject(response.body()).getLong("totalViews");
                JSONAssert.assertEquals("""
                        {"contentId":"%s","totalViews":%d}
                        """.formatted(ID, total), response.body(), JSONCompareMode.STRICT);
                counts.add(total);
            }

            assertThat(counts).containsExactlyInAnyOrder(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L);
            var rankings = analyticsRedisTemplate.keys("content:popular:*");
            assertThat(rankings).hasSize(1);
            var rankingKey = rankings.iterator().next();
            assertThat(analyticsRedisTemplate.keys("*")).containsExactlyInAnyOrder(
                    rankingKey, "content:views:total:" + ID);
            assertThat(analyticsRedisTemplate.opsForValue().get("content:views:total:" + ID)).isEqualTo("10");
            assertThat(analyticsRedisTemplate.getExpire("content:views:total:" + ID, TimeUnit.SECONDS)).isEqualTo(-1);
            assertThat(analyticsRedisTemplate.opsForZSet().size(rankingKey)).isEqualTo(1);
            assertThat(analyticsRedisTemplate.opsForZSet().score(rankingKey, ID.toString())).isEqualTo(10.0);
            assertThat(analyticsRedisTemplate.getExpire(rankingKey, TimeUnit.SECONDS)).isBetween(7140L, 7200L);
            assertThat(content.allContent()).containsExactly(article);
            assertThat(content.allEpisodes()).isEmpty();
            assertThat(users.findAll()).isEmpty();
            assertThat(redisTemplate.keys("*")).isEmpty();
        }
    }

    @Test
    void popularityLoadsRankedContentInOneQuery() throws Exception {
        var podcastId = UUID.fromString("00000000-0000-0000-0000-000000000003");
        var article = content.seedArticle(ID);
        var video = content.seedVideo(OTHER_ID);
        var podcast = content.seedPodcast(podcastId);
        var episode = content.seedEpisode(podcastId);
        var ranking = new LinkedHashMap<UUID, Long>();
        ranking.put(podcastId, 8L);
        ranking.put(MISSING_ID, 7L);
        ranking.put(ID, 5L);
        ranking.put(OTHER_ID, 3L);

        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            if (invocation.getArgument(0, Integer.class) == 1) {
                var first = new LinkedHashMap<UUID, Long>();
                first.put(podcastId, 8L);
                return first;
            }
            return ranking;
        }).when(analyticsService).topContent(anyInt());

        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            var one = get("/api/content/popular?limit=1");
            var oneQueries = statistics.getPrepareStatementCount();

            statistics.clear();
            var multiple = get("/api/content/popular?limit=4");
            var multipleQueries = statistics.getPrepareStatementCount();

            var podcastJson = """
                    {"id":"00000000-0000-0000-0000-000000000003","type":"PODCAST","title":"Podcast",
                     "text":null,"author":null,"publicationDate":null,"url":null,
                     "audioUrl":"https://example.com/audio","durationSeconds":null,
                     "episodes":[{"number":1,"title":"Episode","durationSeconds":60}],
                     "createdAt":"2026-01-01T12:00:00Z","updatedAt":"2026-01-01T12:00:00Z"}
                    """;
            assertThat(one.statusCode()).isEqualTo(200);
            JSONAssert.assertEquals("[{\"content\":" + podcastJson + ",\"views\":8}]",
                    one.body(), JSONCompareMode.STRICT);
            assertThat(multiple.statusCode()).isEqualTo(200);
            JSONAssert.assertEquals("[{\"content\":" + podcastJson + ",\"views\":8},"
                            + "{\"content\":" + ARTICLE + ",\"views\":5},"
                            + "{\"content\":" + VIDEO + ",\"views\":3}]",
                    multiple.body(), JSONCompareMode.STRICT);
            assertThat(oneQueries).isEqualTo(1);
            assertThat(multipleQueries).isEqualTo(1);
            assertThat(content.allContent()).containsExactlyInAnyOrder(article, video, podcast);
            assertThat(content.allEpisodes()).containsExactly(episode);
            assertThat(users.findAll()).isEmpty();
            assertThat(redisTemplate.keys("*")).isEmpty();
            assertThat(analyticsRedisTemplate.keys("*")).isEmpty();
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    @Test
    void returnsErrorForViewWhenRedisIsUnavailable() throws Exception {
        var article = content.seedArticle(ID);
        failRedisConnections(analyticsRedisConnectionFactory);

        try {
            var response = postJson("/api/content/" + ID + "/views", "");

            assertThat(response.statusCode()).isEqualTo(503);
            JSONAssert.assertEquals("""
                    {"timestamp":"dynamic","status":503,"error":"Service Unavailable",
                     "message":"Analytics temporarily unavailable","path":"/api/content/%s/views"}
                    """.formatted(ID), response.body(), ERROR_COMPARATOR);

            assertThat(content.allContent()).containsExactly(article);
            assertThat(content.allEpisodes()).isEmpty();
            assertThat(users.findAll()).isEmpty();
            verify(analyticsRedisConnectionFactory, atLeastOnce()).getConnection();
        } finally {
            reset(analyticsRedisConnectionFactory);
        }
    }

    @Test
    void returnsErrorForPopularityWhenRedisIsUnavailable() throws Exception {
        var article = content.seedArticle(ID);
        failRedisConnections(analyticsRedisConnectionFactory);

        try {
            var response = get("/api/content/popular");

            assertThat(response.statusCode()).isEqualTo(503);
            JSONAssert.assertEquals("""
                    {"timestamp":"dynamic","status":503,"error":"Service Unavailable",
                     "message":"Analytics temporarily unavailable","path":"/api/content/popular"}
                    """, response.body(), ERROR_COMPARATOR);

            assertThat(content.allContent()).containsExactly(article);
            assertThat(content.allEpisodes()).isEmpty();
            assertThat(users.findAll()).isEmpty();
            verify(analyticsRedisConnectionFactory, atLeastOnce()).getConnection();
        } finally {
            reset(analyticsRedisConnectionFactory);
        }
    }

    @Test
    void cacheAdviceWrapsTheDatabaseTransaction() {
        var advisors = ((Advised) contentService).getAdvisors();
        int cacheIndex = -1;
        int transactionIndex = -1;

        for (int i = 0; i < advisors.length; i++) {
            if (advisors[i].getAdvice() instanceof CacheInterceptor) {
                cacheIndex = i;
            } else if (advisors[i].getAdvice() instanceof TransactionInterceptor) {
                transactionIndex = i;
            }
        }

        assertThat(cacheIndex).isGreaterThanOrEqualTo(0);
        assertThat(transactionIndex).isGreaterThan(cacheIndex);
    }

    @Test
    void returnsEmptyPopularityRanking() throws Exception {
        var response = get("/api/content/popular");

        assertThat(response.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals("[]", response.body(), JSONCompareMode.STRICT);

        assertThat(content.allContent()).isEmpty();
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(redisTemplate.keys("*")).isEmpty();
        assertThat(users.findAll()).isEmpty();
    }

    @Test
    void rejectsViewForMissingContent() throws Exception {
        var response = postJson("/api/content/" + MISSING_ID + "/views", "");

        assertThat(response.statusCode()).isEqualTo(404);
        JSONAssert.assertEquals("""
                {"timestamp":"dynamic","status":404,"error":"Not Found",
                 "message":"Content not found: %s","path":"/api/content/%s/views"}
                """.formatted(MISSING_ID, MISSING_ID), response.body(), ERROR_COMPARATOR);

        assertThat(content.allContent()).isEmpty();
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(redisTemplate.keys("*")).isEmpty();
        assertThat(users.findAll()).isEmpty();
    }

    @Test
    void rejectsInvalidContentId() throws Exception {
        var response = get("/api/content/not-a-uuid");

        assertThat(response.statusCode()).isEqualTo(400);
        JSONAssert.assertEquals("""
                {"timestamp":"dynamic","status":400,"error":"Bad Request",
                 "message":"Invalid value for parameter: id","path":"/api/content/not-a-uuid"}
                """, response.body(), ERROR_COMPARATOR);

        assertThat(content.allContent()).isEmpty();
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(redisTemplate.keys("*")).isEmpty();
        assertThat(users.findAll()).isEmpty();
    }
}

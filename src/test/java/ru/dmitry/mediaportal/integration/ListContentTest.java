package ru.dmitry.mediaportal.integration;

import ru.dmitry.mediaportal.integration.support.ContentFixture;
import ru.dmitry.mediaportal.integration.support.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.json.JSONObject;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.TestPropertySource;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import ru.dmitry.mediaportal.service.ContentService;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static ru.dmitry.mediaportal.integration.support.JsonComparators.ERROR_COMPARATOR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.eq;

@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class ListContentTest extends IntegrationTest {
    private static final UUID ARTICLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID VIDEO_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID PODCAST_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");

    private static final String ARTICLE = """
            {"id":"00000000-0000-0000-0000-000000000001","type":"ARTICLE","title":"Article",
             "createdAt":"2026-01-01T10:00:00Z","updatedAt":"2026-01-01T10:00:00Z"}
            """;
    private static final String VIDEO = """
            {"id":"00000000-0000-0000-0000-000000000002","type":"VIDEO","title":"Video",
             "createdAt":"2026-01-01T11:00:00Z","updatedAt":"2026-01-01T11:00:00Z"}
            """;
    private static final String PODCAST = """
            {"id":"00000000-0000-0000-0000-000000000003","type":"PODCAST","title":"Podcast",
             "createdAt":"2026-01-01T12:00:00Z","updatedAt":"2026-01-01T12:00:00Z"}
            """;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @MockitoSpyBean
    private ContentService contentService;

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
    void returnsEmptyList() throws Exception {
        var response = get("/api/content");

        assertThat(response.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(pageJson("[]", 0, 20, 0, 0), response.body(), JSONCompareMode.STRICT);

        assertThat(content.allContent()).isEmpty();
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("unexpectedFailures")
    void returnsInternalServerErrorForUnexpectedFailure(RuntimeException exception) throws Exception {
        var article = content.seedArticle(ARTICLE_ID);
        doThrow(exception).when(contentService).findAll(isNull(), eq(0), eq(20));

        var response = get("/api/content");

        assertThat(response.statusCode()).isEqualTo(500);
        JSONAssert.assertEquals("""
                {"timestamp":"dynamic","status":500,"error":"Internal Server Error","path":"/api/content"}
                """, response.body(), ERROR_COMPARATOR);
        assertThat(content.allContent()).containsExactly(article);
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();
    }

    private static Stream<Arguments> unexpectedFailures() {
        return Stream.of(
                Arguments.of(new IllegalStateException("Unexpected failure")),
                Arguments.of(new DataIntegrityViolationException("Unexpected constraint violation")));
    }

    @Test
    void listsAllContentNewestFirst() throws Exception {
        var data = seedContent();

        var response = get("/api/content");

        assertThat(response.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(pageJson("[" + PODCAST + "," + VIDEO + "," + ARTICLE + "]", 0, 20, 3, 1),
                response.body(), JSONCompareMode.STRICT);

        assertUnchanged(data);
    }

    @ParameterizedTest(name = "type={0}")
    @MethodSource("contentTypes")
    void filtersByContentType(String type, String expected) throws Exception {
        var data = seedContent();

        var response = get("/api/content?type=" + type);

        assertThat(response.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(pageJson("[" + expected + "]", 0, 20, 1, 1), response.body(), JSONCompareMode.STRICT);

        assertUnchanged(data);
    }

    @Test
    void rejectsUnknownContentType() throws Exception {
        var data = seedContent();

        var response = get("/api/content?type=UNKNOWN");

        assertThat(response.statusCode()).isEqualTo(400);
        JSONAssert.assertEquals("""
                {"timestamp":"dynamic","status":400,"error":"Bad Request",
                 "message":"Invalid content type","path":"/api/content"}
                """, response.body(), ERROR_COMPARATOR);

        assertUnchanged(data);
    }

    @Test
    void paginatesContentAndPreservesOrdering() throws Exception {
        var data = seedContent();

        var first = get("/api/content?page=0&size=2");
        var second = get("/api/content?page=1&size=2");
        var beyond = get("/api/content?page=2&size=2");

        assertThat(first.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(pageJson("[" + PODCAST + "," + VIDEO + "]", 0, 2, 3, 2),
                first.body(), JSONCompareMode.STRICT);
        assertThat(second.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(pageJson("[" + ARTICLE + "]", 1, 2, 3, 2),
                second.body(), JSONCompareMode.STRICT);
        assertThat(beyond.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(pageJson("[]", 2, 2, 3, 2), beyond.body(), JSONCompareMode.STRICT);

        assertUnchanged(data);
    }

    @Test
    void acceptsMaximumPage() throws Exception {
        var data = seedContent();

        var response = get("/api/content?page=10000&size=100");

        assertThat(response.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(pageJson("[]", 10000, 100, 3, 1), response.body(), JSONCompareMode.STRICT);
        assertUnchanged(data);
    }

    @Test
    void ordersEqualTimestampsByIdAcrossPages() throws Exception {
        content.seedArticle(ARTICLE_ID);
        content.seedVideo(VIDEO_ID);
        jdbc.update("UPDATE content SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.from(java.time.Instant.parse("2026-01-01T10:00:00Z")), VIDEO_ID);
        var rows = content.allContent();
        var video = new JSONObject(VIDEO);
        video.put("createdAt", "2026-01-01T10:00:00Z");

        var first = get("/api/content?page=0&size=1");
        var second = get("/api/content?page=1&size=1");

        assertThat(first.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(pageJson("[" + video + "]", 0, 1, 2, 2), first.body(), JSONCompareMode.STRICT);
        assertThat(second.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(pageJson("[" + ARTICLE + "]", 1, 1, 2, 2), second.body(), JSONCompareMode.STRICT);
        assertThat(content.allContent()).containsExactlyInAnyOrderElementsOf(rows);
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();
    }

    @Test
    void filteredPagesReportFilteredTotals() throws Exception {
        var data = seedContent();

        var response = get("/api/content?type=PODCAST&page=0&size=1");

        assertThat(response.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(pageJson("[" + PODCAST + "]", 0, 1, 1, 1),
                response.body(), JSONCompareMode.STRICT);
        assertUnchanged(data);
    }

    @ParameterizedTest
    @MethodSource("invalidPagination")
    void rejectsInvalidPagination(String query, String message) throws Exception {
        var data = seedContent();

        var response = get("/api/content?" + query);

        assertThat(response.statusCode()).isEqualTo(400);
        JSONAssert.assertEquals("""
                {"timestamp":"dynamic","status":400,"error":"Bad Request",
                 "message":"%s","path":"/api/content"}
                """.formatted(message), response.body(), ERROR_COMPARATOR);
        assertUnchanged(data);
    }

    private static Stream<Arguments> invalidPagination() {
        return Stream.of(
                Arguments.of("page=-1", "findAll.page: must be greater than or equal to 0"),
                Arguments.of("page=10001", "findAll.page: must be less than or equal to 10000"),
                Arguments.of("size=0", "findAll.size: must be greater than or equal to 1"),
                Arguments.of("size=101", "findAll.size: must be less than or equal to 100"),
                Arguments.of("page=bad", "Invalid value for parameter: page"));
    }

    @Test
    void listingDoesNotFetchEpisodesPerRecord() throws Exception {
        var data = seedContent();
        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();

        statistics.clear();
        var first = get("/api/content?page=0&size=1");
        long oneItemQueries = statistics.getPrepareStatementCount();

        statistics.clear();
        var second = get("/api/content?page=0&size=2");
        long twoItemQueries = statistics.getPrepareStatementCount();

        assertThat(first.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(pageJson("[" + PODCAST + "]", 0, 1, 3, 3), first.body(), JSONCompareMode.STRICT);
        assertThat(second.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals(pageJson("[" + PODCAST + "," + VIDEO + "]", 0, 2, 3, 2),
                second.body(), JSONCompareMode.STRICT);
        assertThat(oneItemQueries).isEqualTo(2);
        assertThat(twoItemQueries).isEqualTo(2);
        assertUnchanged(data);
    }

    private static String pageJson(String items, int page, int size, int totalElements, int totalPages) {
        return """
                {"content":%s,"page":%d,"size":%d,"totalElements":%d,"totalPages":%d}
                """.formatted(items, page, size, totalElements, totalPages);
    }

    private static Stream<Arguments> contentTypes() {
        return Stream.of(
                Arguments.of("ARTICLE", ARTICLE),
                Arguments.of("VIDEO", VIDEO),
                Arguments.of("PODCAST", PODCAST));
    }

    private SeedData seedContent() {
        var article = content.seedArticle(ARTICLE_ID);
        var video = content.seedVideo(VIDEO_ID);
        var podcast = content.seedPodcast(PODCAST_ID);
        var episode = content.seedEpisode(PODCAST_ID);
        return new SeedData(List.of(article, video, podcast), episode);
    }

    private void assertUnchanged(SeedData data) {
        assertThat(content.allContent()).containsExactlyInAnyOrderElementsOf(data.content());
        assertThat(content.allEpisodes()).containsExactly(data.episode());
        assertThat(users.findAll()).isEmpty();
    }

    private record SeedData(List<Map<String, Object>> content, Map<String, Object> episode) {
    }
}

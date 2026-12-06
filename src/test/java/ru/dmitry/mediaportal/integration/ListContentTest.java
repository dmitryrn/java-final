package ru.dmitry.mediaportal.integration;

import ru.dmitry.mediaportal.integration.support.ContentFixture;
import ru.dmitry.mediaportal.integration.support.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import ru.dmitry.mediaportal.service.ContentService;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static ru.dmitry.mediaportal.integration.support.JsonComparators.ERROR_COMPARATOR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.isNull;

class ListContentTest extends IntegrationTest {
    private static final UUID ARTICLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID VIDEO_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID PODCAST_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");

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
    private static final String PODCAST = """
            {"id":"00000000-0000-0000-0000-000000000003","type":"PODCAST","title":"Podcast",
             "text":null,"author":null,"publicationDate":null,"url":null,
             "audioUrl":"https://example.com/audio","durationSeconds":null,
             "episodes":[{"number":1,"title":"Episode","durationSeconds":60}],
             "createdAt":"2026-01-01T12:00:00Z","updatedAt":"2026-01-01T12:00:00Z"}
            """;

    @Autowired
    private JdbcTemplate jdbc;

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
        JSONAssert.assertEquals("[]", response.body(), JSONCompareMode.STRICT);

        assertThat(content.allContent()).isEmpty();
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("unexpectedFailures")
    void returnsInternalServerErrorForUnexpectedFailure(RuntimeException exception) throws Exception {
        var article = content.seedArticle(ARTICLE_ID);
        doThrow(exception).when(contentService).findAll(isNull());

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
        JSONAssert.assertEquals("[" + PODCAST + "," + VIDEO + "," + ARTICLE + "]",
                response.body(), JSONCompareMode.STRICT);

        assertUnchanged(data);
    }

    @ParameterizedTest(name = "type={0}")
    @MethodSource("contentTypes")
    void filtersByContentType(String type, String expected) throws Exception {
        var data = seedContent();

        var response = get("/api/content?type=" + type);

        assertThat(response.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals("[" + expected + "]", response.body(), JSONCompareMode.STRICT);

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

package ru.dmitry.mediaportal.integration;

import ru.dmitry.mediaportal.integration.support.ContentFixture;
import ru.dmitry.mediaportal.integration.support.IntegrationTest;
import ru.dmitry.mediaportal.service.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;
import java.util.stream.Stream;

import static ru.dmitry.mediaportal.integration.support.ContentAssertions.assertCreated;
import static ru.dmitry.mediaportal.integration.support.JsonComparators.ERROR_COMPARATOR;
import static org.assertj.core.api.Assertions.assertThat;

class CreateContentTest extends IntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JwtService jwtService;

    private ContentFixture content;
    private Map<String, Object> editor;
    private String token;

    @BeforeEach
    void setUpContent() {
        content = new ContentFixture(jdbc);
        content.clear();
        editor = users.seed("editor", "password123", "ADMIN");
        token = jwtService.createToken("editor", "ADMIN");
    }

    @AfterEach
    void cleanContent() {
        content.clear();
    }

    @Test
    void createsArticle() throws Exception {
        var response = postJson("/api/content", """
                {"type":"ARTICLE","title":" Article ","text":"Text","author":"Author",
                 "publicationDate":"2026-10-20"}
                """, token);

        assertThat(response.statusCode()).isEqualTo(201);
        assertCreated(content, response.body(), """
                {"type":"ARTICLE","title":"Article","text":"Text","author":"Author",
                 "publicationDate":"2026-10-20","url":null,"audioUrl":null,
                 "durationSeconds":null,"episodes":[]}
                """);

        assertThat(users.findAll()).containsExactly(editor);
    }

    @Test
    void createsVideo() throws Exception {
        var response = postJson("/api/content", """
                {"type":"VIDEO","title":"Video","url":"https://example.com/video",
                 "durationSeconds":120}
                """, token);

        assertThat(response.statusCode()).isEqualTo(201);
        assertCreated(content, response.body(), """
                {"type":"VIDEO","title":"Video","text":null,"author":null,
                 "publicationDate":null,"url":"https://example.com/video","audioUrl":null,
                 "durationSeconds":120,"episodes":[]}
                """);

        assertThat(users.findAll()).containsExactly(editor);
    }

    @Test
    void createsPodcastWithEpisodes() throws Exception {
        var response = postJson("/api/content", """
                {"type":"PODCAST","title":"Podcast","audioUrl":"https://example.com/audio",
                 "episodes":[{"number":1,"title":"First","durationSeconds":60},
                             {"number":2,"title":"Second","durationSeconds":90}]}
                """, token);

        assertThat(response.statusCode()).isEqualTo(201);
        assertCreated(content, response.body(), """
                {"type":"PODCAST","title":"Podcast","text":null,"author":null,
                 "publicationDate":null,"url":null,"audioUrl":"https://example.com/audio",
                 "durationSeconds":null,"episodes":[
                   {"number":1,"title":"First","durationSeconds":60},
                   {"number":2,"title":"Second","durationSeconds":90}]}
                """);

        assertThat(users.findAll()).containsExactly(editor);
    }

    @Test
    void rejectsArticleWithoutAuthor() throws Exception {
        var response = postJson("/api/content", """
                {"type":"ARTICLE","title":"Article","text":"Text","publicationDate":"2026-10-20"}
                """, token);

        assertThat(response.statusCode()).isEqualTo(400);
        JSONAssert.assertEquals("""
                {"timestamp":"dynamic","status":400,"error":"Bad Request",
                 "message":"Article author is required","path":"/api/content"}
                """, response.body(), ERROR_COMPARATOR);

        assertThat(content.allContent()).isEmpty();
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).containsExactly(editor);
    }

    @ParameterizedTest
    @MethodSource("oversizedFields")
    void rejectsOversizedFields(String field, String json) throws Exception {
        var response = postJson("/api/content", json, token);

        assertThat(response.statusCode()).isEqualTo(400);
        JSONAssert.assertEquals("""
                {"timestamp":"dynamic","status":400,"error":"Bad Request",
                 "message":"%s: size must be between 0 and 255","path":"/api/content"}
                """.formatted(field), response.body(), ERROR_COMPARATOR);

        assertThat(content.allContent()).isEmpty();
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).containsExactly(editor);
    }

    private static Stream<Arguments> oversizedFields() {
        String longValue = "a".repeat(256);
        return Stream.of(
                Arguments.of("title", """
                        {"type":"ARTICLE","title":"%s","text":"Text","author":"Author","publicationDate":"2026-01-01"}
                        """.formatted(longValue)),
                Arguments.of("author", """
                        {"type":"ARTICLE","title":"Article","text":"Text","author":"%s","publicationDate":"2026-01-01"}
                        """.formatted(longValue)),
                Arguments.of("url", """
                        {"type":"VIDEO","title":"Video","url":"%s","durationSeconds":1}
                        """.formatted(longValue)),
                Arguments.of("audioUrl", """
                        {"type":"PODCAST","title":"Podcast","audioUrl":"%s",
                         "episodes":[{"number":1,"title":"Episode","durationSeconds":1}]}
                        """.formatted(longValue)),
                Arguments.of("episodes[0].title", """
                        {"type":"PODCAST","title":"Podcast","audioUrl":"audio",
                         "episodes":[{"number":1,"title":"%s","durationSeconds":1}]}
                        """.formatted(longValue)));
    }
}

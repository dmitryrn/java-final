package ru.dmitry.mediaportal.integration;

import ru.dmitry.mediaportal.integration.support.ContentFixture;
import ru.dmitry.mediaportal.integration.support.IntegrationTest;
import ru.dmitry.mediaportal.service.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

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
}

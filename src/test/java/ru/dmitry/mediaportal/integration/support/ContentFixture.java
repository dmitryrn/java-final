package ru.dmitry.mediaportal.integration.support;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ContentFixture {
    private final JdbcTemplate jdbc;

    public ContentFixture(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void clear() {
        jdbc.update("DELETE FROM content_episodes");
        jdbc.update("DELETE FROM content");
    }

    public List<Map<String, Object>> allContent() {
        return jdbc.queryForList("SELECT * FROM content");
    }

    public List<Map<String, Object>> allEpisodes() {
        return jdbc.queryForList("SELECT * FROM content_episodes");
    }

    public Map<String, Object> seedArticle(UUID id) {
        Map<String, Object> row = baseRow(id, "ARTICLE", "Article", "2026-01-01T10:00:00Z");
        row.put("text", "Article text");
        row.put("author", "Author");
        row.put("publication_date", Date.valueOf("2026-01-01"));
        insert(row);
        return row;
    }

    public Map<String, Object> seedVideo(UUID id) {
        Map<String, Object> row = baseRow(id, "VIDEO", "Video", "2026-01-01T11:00:00Z");
        row.put("url", "https://example.com/video");
        row.put("duration_seconds", 120);
        insert(row);
        return row;
    }

    public Map<String, Object> seedPodcast(UUID id) {
        Map<String, Object> row = baseRow(id, "PODCAST", "Podcast", "2026-01-01T12:00:00Z");
        row.put("audio_url", "https://example.com/audio");
        insert(row);
        return row;
    }

    public Map<String, Object> seedEpisode(UUID contentId) {
        var row = Map.<String, Object>of(
                "content_id", contentId, "episode_order", 0, "number", 1,
                "title", "Episode", "duration_seconds", 60);
        jdbc.update("""
                INSERT INTO content_episodes (content_id, episode_order, number, title, duration_seconds)
                VALUES (?, ?, ?, ?, ?)
                """, contentId, 0, 1, "Episode", 60);
        return row;
    }

    private Map<String, Object> baseRow(UUID id, String type, String title, String timestamp) {
        var row = new LinkedHashMap<String, Object>();
        row.put("id", id);
        row.put("type", type);
        row.put("title", title);
        row.put("text", null);
        row.put("author", null);
        row.put("publication_date", null);
        row.put("url", null);
        row.put("audio_url", null);
        row.put("duration_seconds", null);
        row.put("created_at", Timestamp.from(Instant.parse(timestamp)));
        row.put("updated_at", Timestamp.from(Instant.parse(timestamp)));
        return row;
    }

    private void insert(Map<String, Object> row) {
        jdbc.update("""
                INSERT INTO content (id, type, title, text, author, publication_date, url, audio_url,
                                     duration_seconds, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.get("id"), row.get("type"), row.get("title"), row.get("text"), row.get("author"),
                row.get("publication_date"), row.get("url"), row.get("audio_url"), row.get("duration_seconds"),
                row.get("created_at"), row.get("updated_at"));
    }
}

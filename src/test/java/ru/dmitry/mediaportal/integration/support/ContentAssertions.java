package ru.dmitry.mediaportal.integration.support;

import org.json.JSONObject;
import org.json.JSONException;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

public final class ContentAssertions {
    private ContentAssertions() {
    }

    public static void assertCreated(ContentFixture content, String responseBody, String expectedBody)
            throws Exception {
        var actual = new JSONObject(responseBody);
        var expected = new JSONObject(expectedBody);
        UUID id = UUID.fromString(actual.getString("id"));
        Instant createdAt = Instant.parse(actual.getString("createdAt"));
        Instant updatedAt = Instant.parse(actual.getString("updatedAt"));

        expected.put("id", id.toString());
        expected.put("createdAt", createdAt.toString());
        expected.put("updatedAt", updatedAt.toString());
        JSONAssert.assertEquals(expected.toString(), responseBody, JSONCompareMode.STRICT);

        var rows = content.allContent();
        assertThat(rows).hasSize(1);
        var row = rows.getFirst();
        assertThat(Duration.between(createdAt, ((Timestamp) row.get("created_at")).toInstant()).abs())
                .isLessThanOrEqualTo(Duration.ofNanos(1_000));
        assertThat(Duration.between(updatedAt, ((Timestamp) row.get("updated_at")).toInstant()).abs())
                .isLessThanOrEqualTo(Duration.ofNanos(1_000));

        Map<String, Object> expectedRow = new LinkedHashMap<>();
        expectedRow.put("id", id);
        expectedRow.put("type", expected.getString("type"));
        expectedRow.put("title", expected.getString("title"));
        expectedRow.put("text", value(expected, "text"));
        expectedRow.put("author", value(expected, "author"));
        expectedRow.put("publication_date", expected.isNull("publicationDate")
                ? null : Date.valueOf(expected.getString("publicationDate")));
        expectedRow.put("url", value(expected, "url"));
        expectedRow.put("audio_url", value(expected, "audioUrl"));
        expectedRow.put("duration_seconds", value(expected, "durationSeconds"));
        expectedRow.put("created_at", row.get("created_at"));
        expectedRow.put("updated_at", row.get("updated_at"));
        assertThat(row).isEqualTo(expectedRow);

        List<Map<String, Object>> expectedEpisodes = new ArrayList<>();
        var episodes = expected.getJSONArray("episodes");
        for (int i = 0; i < episodes.length(); i++) {
            var episode = episodes.getJSONObject(i);
            expectedEpisodes.add(Map.of(
                    "content_id", id,
                    "episode_order", i,
                    "number", episode.getInt("number"),
                    "title", episode.getString("title"),
                    "duration_seconds", episode.getInt("durationSeconds")));
        }
        assertThat(content.allEpisodes()).containsExactlyInAnyOrderElementsOf(expectedEpisodes);
    }

    private static Object value(JSONObject json, String key) throws JSONException {
        return json.isNull(key) ? null : json.get(key);
    }
}

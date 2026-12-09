package ru.dmitry.mediaportal.integration;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.jdbc.core.JdbcTemplate;
import ru.dmitry.mediaportal.integration.support.ContentFixture;
import ru.dmitry.mediaportal.integration.support.UserFixture;
import ru.dmitry.mediaportal.service.JwtService;

import java.net.http.HttpResponse;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class RedisRouteCases {
    private final ContentFixture content;
    private final UserFixture users;
    private final JwtService jwtService;

    RedisRouteCases(JdbcTemplate jdbc, UserFixture users, JwtService jwtService) {
        this.content = new ContentFixture(jdbc);
        this.users = users;
        this.jwtService = jwtService;
    }

    private record SeedData(String token, Map<String, Object> admin) {}

    record RouteCase(String method, String path, String body, Function<RedisRouteCases, SeedData> seed,
                             int expectedStatus, String expectedBody, String expectedDatabaseContent) {
        @Override
        public String toString() {
            return method + " " + path;
        }
    }

    private static class RouteBuilder {
        private String method;
        private String path;
        private String body = "";
        private Function<RedisRouteCases, SeedData> seed;
        private int expectedStatus;
        private String expectedBody;
        private String expectedDatabaseContent;

        private RouteBuilder method(String value) { method = value; return this; }
        private RouteBuilder path(String value) { path = value; return this; }
        private RouteBuilder body(String value) { body = value; return this; }
        private RouteBuilder seed(Function<RedisRouteCases, SeedData> value) { seed = value; return this; }
        private RouteBuilder expectedStatus(int value) { expectedStatus = value; return this; }
        private RouteBuilder expectedBody(String value) { expectedBody = value; return this; }
        private RouteBuilder expectedDatabaseContent(String value) { expectedDatabaseContent = value; return this; }
        private RouteCase build() {
            return new RouteCase(method, path, body, seed, expectedStatus,
                    expectedBody, expectedDatabaseContent);
        }
    }

    private static RouteBuilder route() {
        return new RouteBuilder();
    }

    static Stream<RouteCase> routes() {
        return Stream.of(
                route()
                        .method("GET")
                        .path("/api/content/00000000-0000-0000-0000-000000000001")
                        .body("")
                        .seed(test -> {
                            test.seedArticle();
                            return new SeedData(null, null);
                        })
                        .expectedStatus(200)
                        .expectedBody("""
                                {"id":"00000000-0000-0000-0000-000000000001","type":"ARTICLE","title":"Article",
                                 "text":"Article text","author":"Author","publicationDate":"2026-01-01","url":null,
                                 "audioUrl":null,"durationSeconds":null,"episodes":[],
                                 "createdAt":"2026-01-01T10:00:00Z","updatedAt":"2026-01-01T10:00:00Z"}
                                """)
                        .expectedDatabaseContent("""
                                [{"id":"00000000-0000-0000-0000-000000000001","type":"ARTICLE","title":"Article",
                                  "text":"Article text","author":"Author","publication_date":"2026-01-01","url":null,
                                  "audio_url":null,"duration_seconds":null,"created_at":"2026-01-01T10:00:00Z",
                                  "updated_at":"2026-01-01T10:00:00Z"}]
                                """)
                        .build(),
                route()
                        .method("PUT")
                        .path("/api/content/00000000-0000-0000-0000-000000000001")
                        .body("""
                                {"type":"ARTICLE","title":"Updated","text":"New text","author":"New author",
                                 "publicationDate":"2026-02-01"}
                                """)
                        .seed(test -> {
                            test.seedArticle();
                            return test.seedAdmin();
                        })
                        .expectedStatus(200)
                        .expectedBody("""
                                {"id":"00000000-0000-0000-0000-000000000001","type":"ARTICLE","title":"Updated",
                                 "text":"New text","author":"New author","publicationDate":"2026-02-01","url":null,
                                 "audioUrl":null,"durationSeconds":null,"episodes":[],
                                 "createdAt":"2026-01-01T10:00:00Z","updatedAt":"dynamic"}
                                """)
                        .expectedDatabaseContent("""
                                [{"id":"00000000-0000-0000-0000-000000000001","type":"ARTICLE","title":"Updated",
                                  "text":"New text","author":"New author","publication_date":"2026-02-01","url":null,
                                  "audio_url":null,"duration_seconds":null,"created_at":"2026-01-01T10:00:00Z",
                                  "updated_at":"dynamic"}]
                                """)
                        .build(),
                route()
                        .method("DELETE")
                        .path("/api/content/00000000-0000-0000-0000-000000000001")
                        .body("")
                        .seed(test -> {
                            test.seedArticle();
                            return test.seedAdmin();
                        })
                        .expectedStatus(204)
                        .expectedBody("")
                        .expectedDatabaseContent("[]")
                        .build(),
                route()
                        .method("POST")
                        .path("/api/content/00000000-0000-0000-0000-000000000001/views")
                        .body("")
                        .seed(test -> {
                            test.seedArticle();
                            return new SeedData(null, null);
                        })
                        .expectedStatus(503)
                        .expectedBody("""
                                {"timestamp":"dynamic","status":503,"error":"Service Unavailable",
                                 "message":"Analytics temporarily unavailable",
                                 "path":"/api/content/00000000-0000-0000-0000-000000000001/views"}
                                """)
                        .expectedDatabaseContent("""
                                [{"id":"00000000-0000-0000-0000-000000000001","type":"ARTICLE","title":"Article",
                                  "text":"Article text","author":"Author","publication_date":"2026-01-01","url":null,
                                  "audio_url":null,"duration_seconds":null,"created_at":"2026-01-01T10:00:00Z",
                                  "updated_at":"2026-01-01T10:00:00Z"}]
                                """)
                        .build(),
                route()
                        .method("GET")
                        .path("/api/content/popular")
                        .body("")
                        .seed(test -> new SeedData(null, null))
                        .expectedStatus(503)
                        .expectedBody("""
                                {"timestamp":"dynamic","status":503,"error":"Service Unavailable",
                                 "message":"Analytics temporarily unavailable","path":"/api/content/popular"}
                                """)
                        .expectedDatabaseContent("[]")
                        .build());
    }

    @FunctionalInterface
    interface Request {
        HttpResponse<String> send(String method, String path, String body, String token) throws Exception;
    }

    void check(RouteCase route, Request request)
            throws JSONException {
        var seed = route.seed().apply(this);
        var response = org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> request.send(route.method(), route.path(), route.body(), seed.token()));

        assertThat(response.statusCode()).isEqualTo(route.expectedStatus());

        if (route.expectedBody().isEmpty()) {
            assertThat(response.body()).isEmpty();
        } else {
            var expected = new JSONObject(route.expectedBody());
            var actual = new JSONObject(response.body());

            for (var field : new String[]{"timestamp", "updatedAt"}) {
                if ("dynamic".equals(expected.optString(field))) {
                    var instant = Instant.parse(actual.getString(field));
                    expected.put(field, instant.toString());
                }
            }

            JSONAssert.assertEquals(expected.toString(), response.body(), JSONCompareMode.STRICT);
        }

        var expectedRows = new JSONArray(route.expectedDatabaseContent());
        var actualRows = new JSONArray();

        for (var row : content.allContent()) {
            var normalized = new LinkedHashMap<String, Object>();
            row.forEach((key, value) -> normalized.put(key,
                    value == null ? JSONObject.NULL
                            : value instanceof Timestamp timestamp ? timestamp.toInstant().toString()
                            : value instanceof Date || value instanceof UUID ? value.toString() : value));
            actualRows.put(new JSONObject(normalized));
        }

        assertThat(actualRows.length()).isEqualTo(expectedRows.length());

        for (int i = 0; i < expectedRows.length(); i++) {
            var expected = expectedRows.getJSONObject(i);
            if ("dynamic".equals(expected.optString("updated_at"))) {
                var actualTime = Instant.parse(actualRows.getJSONObject(i).getString("updated_at"));
                var responseTime = Instant.parse(new JSONObject(response.body()).getString("updatedAt"));
                assertThat(Duration.between(actualTime, responseTime).abs()).isLessThanOrEqualTo(Duration.ofNanos(1_000));
                expected.put("updated_at", actualTime.toString());
            }
        }

        JSONAssert.assertEquals(expectedRows.toString(), actualRows.toString(), JSONCompareMode.STRICT);
        assertThat(content.allEpisodes()).isEmpty();

        if (seed.admin() != null) {
            assertThat(users.findAll()).containsExactly(seed.admin());
        } else {
            assertThat(users.findAll()).isEmpty();
        }
    }

    private void seedArticle() {
        content.seedArticle(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    }

    private SeedData seedAdmin() {
        var admin = users.seed("admin", "password123", "ADMIN");
        return new SeedData(jwtService.createToken("admin", "ADMIN"), admin);
    }

}

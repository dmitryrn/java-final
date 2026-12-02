package ru.dmitry.mediaportal.integration;

import ru.dmitry.mediaportal.integration.support.IntegrationTest;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Duration;
import java.time.Instant;

import static ru.dmitry.mediaportal.integration.support.JsonComparators.ERROR_COMPARATOR;
import static org.assertj.core.api.Assertions.assertThat;

class LoginTest extends IntegrationTest {

    @Autowired
    private JwtDecoder jwtDecoder;

    @Test
    void logsInWithValidCredentials() throws Exception {
        var editor = users.seed("editor", "password123");
        var otherUser = users.seed("other-user", "other-password");

        var response = postJson("/api/auth/login", """
                {"username":"editor","password":"password123"}
                """);

        assertThat(response.statusCode()).isEqualTo(200);
        String token = new JSONObject(response.body()).getString("token");
        JSONAssert.assertEquals("""
                {
                  "token": "%s",
                  "tokenType": "Bearer"
                }
                """.formatted(token), response.body(), JSONCompareMode.STRICT);

        var jwt = jwtDecoder.decode(token);
        assertThat(jwt.getSubject()).isEqualTo("editor");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("media-portal");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("USER");
        assertThat(jwt.getIssuedAt()).isNotNull().isBeforeOrEqualTo(Instant.now());
        assertThat(jwt.getExpiresAt()).isNotNull().isAfter(Instant.now());
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofHours(1));

        assertThat(users.findAll()).containsExactlyInAnyOrder(editor, otherUser);
    }

    @Test
    void rejectsIncorrectPassword() throws Exception {
        var editor = users.seed("editor", "password123");

        var response = postJson("/api/auth/login", """
                {"username":"editor","password":"wrong-password"}
                """);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).isEmpty();

        assertThat(users.findAll()).containsExactly(editor);
    }

    @Test
    void rejectsUnknownUser() throws Exception {
        var editor = users.seed("editor", "password123");

        var response = postJson("/api/auth/login", """
                {"username":"unknown","password":"password123"}
                """);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).isEmpty();

        assertThat(users.findAll()).containsExactly(editor);
    }

    @Test
    void rejectsMissingPassword() throws Exception {
        var editor = users.seed("editor", "password123");

        var response = postJson("/api/auth/login", """
                {"username":"editor"}
                """);

        assertThat(response.statusCode()).isEqualTo(400);
        JSONAssert.assertEquals("""
                {
                  "timestamp": "dynamic",
                  "status": 400,
                  "error": "Bad Request",
                  "message": "password: must not be blank",
                  "path": "/api/auth/login"
                }
                """, response.body(), ERROR_COMPARATOR);

        assertThat(users.findAll()).containsExactly(editor);
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        var editor = users.seed("editor", "password123");

        var response = postJson("/api/auth/login", "{");

        assertThat(response.statusCode()).isEqualTo(400);
        JSONAssert.assertEquals("""
                {
                  "timestamp": "dynamic",
                  "status": 400,
                  "error": "Bad Request",
                  "message": "Malformed JSON request",
                  "path": "/api/auth/login"
                }
                """, response.body(), ERROR_COMPARATOR);

        assertThat(users.findAll()).containsExactly(editor);
    }
}

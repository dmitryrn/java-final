package ru.dmitry.mediaportal.integration;

import ru.dmitry.mediaportal.integration.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import ru.dmitry.mediaportal.repository.UserRepository;

import java.util.Map;
import java.util.UUID;

import static ru.dmitry.mediaportal.integration.support.JsonComparators.ERROR_COMPARATOR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

class RegistrationTest extends IntegrationTest {

    @MockitoSpyBean
    private UserRepository userRepository;

    @Test
    void registersUserAndStoresEncodedPassword() throws Exception {
        var response = postJson("/api/auth/register", """
                {"username":" editor ","password":"password123"}
                """);

        assertThat(response.statusCode()).isEqualTo(201);

        var storedUsers = users.findAll();
        assertThat(storedUsers).hasSize(1);

        var user = storedUsers.getFirst();
        assertThat(user.get("id")).isInstanceOf(UUID.class);
        assertThat(user.get("password")).isInstanceOf(String.class).isNotEqualTo("password123");
        assertThat(passwordEncoder.matches("password123", (String) user.get("password"))).isTrue();

        assertThat(user).isEqualTo(Map.of(
                "id", user.get("id"),
                "username", "editor",
                "password", user.get("password"),
                "role", "USER"));

        JSONAssert.assertEquals("""
                {
                  "id": "%s",
                  "username": "editor"
                }
                """.formatted(user.get("id")), response.body(), JSONCompareMode.STRICT);
    }

    @Test
    void rejectsExistingUsernameWithoutChangingUser() throws Exception {
        var existingUser = users.seed("existing", "existing-password");

        var response = postJson("/api/auth/register", """
                {"username":" existing ","password":"new-password"}
                """);

        assertThat(response.statusCode()).isEqualTo(409);
        JSONAssert.assertEquals("""
                {
                  "timestamp": "dynamic",
                  "status": 409,
                  "error": "Conflict",
                  "message": "Username is already registered",
                  "path": "/api/auth/register"
                }
                """, response.body(), ERROR_COMPARATOR);

        assertThat(users.findAll()).containsExactly(existingUser);
    }

    @Test
    void rejectsUsernameTakenAfterInitialCheck() throws Exception {
        var existingUser = users.seed("existing", "existing-password");
        doReturn(false, true).when(userRepository).existsByUsername("existing");

        var response = postJson("/api/auth/register", """
                {"username":"existing","password":"new-password"}
                """);

        assertThat(response.statusCode()).isEqualTo(409);
        JSONAssert.assertEquals("""
                {"timestamp":"dynamic","status":409,"error":"Conflict",
                 "message":"Username is already registered","path":"/api/auth/register"}
                """, response.body(), ERROR_COMPARATOR);
        assertThat(users.findAll()).containsExactly(existingUser);
    }

    @Test
    void rejectsBlankUsername() throws Exception {
        var response = postJson("/api/auth/register", """
                {"username":"   ","password":"password123"}
                """);

        assertThat(response.statusCode()).isEqualTo(400);
        JSONAssert.assertEquals("""
                {
                  "timestamp": "dynamic",
                  "status": 400,
                  "error": "Bad Request",
                  "message": "username: must not be blank",
                  "path": "/api/auth/register"
                }
                """, response.body(), ERROR_COMPARATOR);

        assertThat(users.findAll()).isEmpty();
    }

    @Test
    void rejectsShortPassword() throws Exception {
        var response = postJson("/api/auth/register", """
                {"username":"new-user","password":"short"}
                """);

        assertThat(response.statusCode()).isEqualTo(400);
        JSONAssert.assertEquals("""
                {
                  "timestamp": "dynamic",
                  "status": 400,
                  "error": "Bad Request",
                  "message": "password: size must be between 8 and 200",
                  "path": "/api/auth/register"
                }
                """, response.body(), ERROR_COMPARATOR);

        assertThat(users.findAll()).isEmpty();
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        var response = postJson("/api/auth/register", "{");

        assertThat(response.statusCode()).isEqualTo(400);
        JSONAssert.assertEquals("""
                {
                  "timestamp": "dynamic",
                  "status": 400,
                  "error": "Bad Request",
                  "message": "Malformed JSON request",
                  "path": "/api/auth/register"
                }
                """, response.body(), ERROR_COMPARATOR);

        assertThat(users.findAll()).isEmpty();
    }
}

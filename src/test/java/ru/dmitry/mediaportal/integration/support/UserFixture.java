package ru.dmitry.mediaportal.integration.support;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public class UserFixture {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    UserFixture(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    public Map<String, Object> seed(String username, String password) {
        return seed(username, password, "USER");
    }

    public Map<String, Object> seed(String username, String password, String role) {
        var user = Map.<String, Object>of(
                "id", UUID.randomUUID(),
                "username", username,
                "password", passwordEncoder.encode(password),
                "role", role);
        jdbc.update("INSERT INTO app_users (id, username, password, role) VALUES (?, ?, ?, ?)",
                user.get("id"), user.get("username"), user.get("password"), user.get("role"));
        return user;
    }

    public void clear() {
        jdbc.update("DELETE FROM app_users");
    }

    public List<Map<String, Object>> findAll() {
        return jdbc.queryForList("SELECT * FROM app_users");
    }
}

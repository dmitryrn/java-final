package ru.dmitry.mediaportal.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import ru.dmitry.mediaportal.integration.support.IntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseMigrationTest extends IntegrationTest {
    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void appliesInitialSchemaOnlyOnceAndPreservesData() {
        var user = users.seed("existing", "password123");

        assertThat(jdbc.queryForList("""
                SELECT version, description, success
                FROM flyway_schema_history
                WHERE version IS NOT NULL
                ORDER BY installed_rank
                """)).containsExactly(java.util.Map.of(
                "version", "1", "description", "create initial schema", "success", true));

        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(users.findAll()).containsExactly(user);
    }
}

package ru.dmitry.mediaportal.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import ru.dmitry.adminbootstrap.AdminBootstrap;
import ru.dmitry.mediaportal.integration.support.IntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseMigrationTest extends IntegrationTest {
    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${spring.datasource.url}")
    private String databaseUrl;

    @Value("${spring.datasource.username}")
    private String databaseUsername;

    @Value("${spring.datasource.password}")
    private String databasePassword;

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

    @Test
    void adminBootstrapUsesMigratedSchemaWithoutRunningFlyway() {
        try (var context = startAdminBootstrap()) {
            assertThat(context.getBeansOfType(Flyway.class)).isEmpty();
        }

        var admin = users.findAll();
        assertThat(admin).hasSize(1);
        assertThat(admin.getFirst().get("username")).isEqualTo("admin");
        assertThat(admin.getFirst().get("role")).isEqualTo("ADMIN");

        try (var context = startAdminBootstrap()) {
            assertThat(context.getBeansOfType(Flyway.class)).isEmpty();
        }
        assertThat(users.findAll()).containsExactlyElementsOf(admin);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND success",
                Integer.class)).isEqualTo(1);
    }

    private org.springframework.context.ConfigurableApplicationContext startAdminBootstrap() {
        return new SpringApplicationBuilder(AdminBootstrap.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=" + databaseUsername,
                        "--spring.datasource.password=" + databasePassword,
                        "--spring.datasource.driver-class-name=org.postgresql.Driver",
                        "--spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect",
                        "--app.admin.username=admin",
                        "--app.admin.password=admin-password");
    }
}

package ru.dmitry.mediaportal.unit.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import ru.dmitry.mediaportal.config.AppProperties;

import static org.assertj.core.api.Assertions.assertThat;

class AppPropertiesTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfiguration.class);

    @Test
    void bindsJwtAndAdminSettings() {
        runner.withPropertyValues(
                "app.jwt.secret=test-secret",
                "app.jwt.expiration-seconds=7200",
                "app.admin.username=editor",
                "app.admin.password=test-password")
                .run(context -> {
                    var properties = context.getBean(AppProperties.class);
                    assertThat(properties.jwt().secret()).isEqualTo("test-secret");
                    assertThat(properties.jwt().expirationSeconds()).isEqualTo(7200);
                    assertThat(properties.admin().username()).isEqualTo("editor");
                    assertThat(properties.admin().password()).isEqualTo("test-password");
                    assertThat(properties.toString()).doesNotContain("test-secret", "test-password");
                });
    }

    @Test
    void usesSafeDefaultsWhenPropertiesAreMissing() {
        runner.run(context -> {
            var properties = context.getBean(AppProperties.class);
            assertThat(properties.jwt().expirationSeconds()).isEqualTo(3600);
            assertThat(properties.admin().username()).isEmpty();
            assertThat(properties.admin().password()).isEmpty();
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AppProperties.class)
    static class TestConfiguration {
    }
}

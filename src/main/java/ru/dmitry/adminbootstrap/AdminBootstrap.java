package ru.dmitry.adminbootstrap;

import ru.dmitry.mediaportal.entity.Role;
import ru.dmitry.mediaportal.config.AppProperties;
import ru.dmitry.mediaportal.entity.UserEntity;
import ru.dmitry.mediaportal.repository.UserRepository;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration(exclude = FlywayAutoConfiguration.class)
@EnableConfigurationProperties(AppProperties.class)
@EntityScan(basePackageClasses = UserEntity.class)
@EnableJpaRepositories(basePackageClasses = UserRepository.class)
public class AdminBootstrap {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    ApplicationRunner createAdministrator(UserRepository users, PasswordEncoder passwords,
            AppProperties properties) {
        return args -> {
            String name = properties.admin().username().trim();
            String password = properties.admin().password();
            if (name.length() < 3 || name.length() > 100 || password.length() < 8) {
                throw new IllegalArgumentException("Set ADMIN_USERNAME (3–100 characters) and ADMIN_PASSWORD (at least 8 characters)");
            }

            var existing = users.findByUsername(name);
            if (existing.isPresent()) {
                if (existing.get().getRole() != Role.ADMIN) {
                    throw new IllegalStateException("Admin username is already used by a non-admin user");
                }
                return;
            }

            users.save(new UserEntity(name, passwords.encode(password), Role.ADMIN));
        };
    }
}

package ru.dmitry.mediaportal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app")
public record AppProperties(@DefaultValue Jwt jwt, @DefaultValue Admin admin) {
    public record Jwt(@DefaultValue("") String secret, @DefaultValue("3600") long expirationSeconds) {
        @Override
        public String toString() {
            return "Jwt[secret=<redacted>, expirationSeconds=" + expirationSeconds + "]";
        }
    }

    public record Admin(@DefaultValue("") String username, @DefaultValue("") String password) {
        @Override
        public String toString() {
            return "Admin[username=" + username + ", password=<redacted>]";
        }
    }
}

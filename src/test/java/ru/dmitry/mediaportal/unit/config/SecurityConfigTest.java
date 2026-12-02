package ru.dmitry.mediaportal.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.JwtException;
import ru.dmitry.mediaportal.entity.Role;
import ru.dmitry.mediaportal.entity.UserEntity;
import ru.dmitry.mediaportal.repository.UserRepository;
import ru.dmitry.mediaportal.service.JwtService;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SecurityConfigTest {
    private final SecurityConfig config = new SecurityConfig();

    @Test
    void mapsJwtRoleToAuthority() {
        var properties = properties("01234567890123456789012345678901");
        var key = config.jwtSecretKey(properties);
        var token = new JwtService(config.jwtEncoder(key), properties).createToken("editor", "ADMIN");

        var jwt = config.jwtDecoder(key).decode(token);
        var authentication = config.jwtAuthenticationConverter().convert(jwt);

        assertThat(authentication.getName()).isEqualTo("editor");
        assertThat(authentication.getAuthorities()).extracting("authority")
                .containsExactlyInAnyOrder("ROLE_ADMIN", "FACTOR_BEARER");
    }

    @Test
    void rejectsTokenSignedWithDifferentKey() {
        var issuer = properties("01234567890123456789012345678901");
        var other = properties("abcdefghijabcdefghijabcdefghij12");
        var token = new JwtService(config.jwtEncoder(config.jwtSecretKey(issuer)), issuer)
                .createToken("editor", "USER");

        assertThatThrownBy(() -> config.jwtDecoder(config.jwtSecretKey(other)).decode(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void passwordEncoderHashesAndVerifiesPasswords() {
        var encoder = config.passwordEncoder();
        var encoded = encoder.encode("password123");

        assertThat(encoded).isNotEqualTo("password123");
        assertThat(encoder.matches("password123", encoded)).isTrue();
        assertThat(encoder.matches("wrong-password", encoded)).isFalse();
    }

    @Test
    void loadsUserWithStoredRole() {
        var users = mock(UserRepository.class);
        when(users.findByUsername("editor"))
                .thenReturn(Optional.of(new UserEntity("editor", "stored-hash", Role.ADMIN)));

        var user = config.userDetailsService(users).loadUserByUsername("editor");

        assertThat(user.getUsername()).isEqualTo("editor");
        assertThat(user.getPassword()).isEqualTo("stored-hash");
        assertThat(user.getAuthorities()).extracting("authority").containsExactly("ROLE_ADMIN");
    }

    @Test
    void rejectsUnknownUser() {
        var users = mock(UserRepository.class);

        assertThatThrownBy(() -> config.userDetailsService(users).loadUserByUsername("missing"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    private AppProperties properties(String secret) {
        return new AppProperties(
                new AppProperties.Jwt(Base64.getEncoder().encodeToString(secret.getBytes(StandardCharsets.UTF_8)), 3600),
                new AppProperties.Admin("", ""));
    }
}

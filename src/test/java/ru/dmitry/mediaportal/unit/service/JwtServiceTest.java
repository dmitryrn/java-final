package ru.dmitry.mediaportal.unit.service;

import ru.dmitry.mediaportal.service.JwtService;
import ru.dmitry.mediaportal.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtServiceTest {
    @Test
    void createsTokenWithExpectedClaimsAndExpiration() {
        JwtEncoder encoder = mock(JwtEncoder.class);
        Jwt encoded = mock(Jwt.class);
        when(encoded.getTokenValue()).thenReturn("encoded-token");
        var parameters = org.mockito.ArgumentCaptor.forClass(JwtEncoderParameters.class);
        when(encoder.encode(parameters.capture())).thenReturn(encoded);

        Instant before = Instant.now();
        var properties = new AppProperties(new AppProperties.Jwt("unused", 3600),
                new AppProperties.Admin("", ""));
        String token = new JwtService(encoder, properties).createToken("editor", "USER");
        Instant after = Instant.now();

        assertThat(token).isEqualTo("encoded-token");
        var claims = parameters.getValue().getClaims();
        assertThat(claims.getSubject()).isEqualTo("editor");
        assertThat(claims.getClaimAsString("iss")).isEqualTo("media-portal");
        assertThat(claims.getClaimAsString("role")).isEqualTo("USER");
        assertThat(claims.getIssuedAt()).isBetween(before, after);
        assertThat(Duration.between(claims.getIssuedAt(), claims.getExpiresAt())).isEqualTo(Duration.ofHours(1));
        assertThat(parameters.getValue().getJwsHeader().getAlgorithm().getName()).isEqualTo("HS256");
    }
}

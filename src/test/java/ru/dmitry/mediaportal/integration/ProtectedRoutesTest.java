package ru.dmitry.mediaportal.integration;

import ru.dmitry.mediaportal.integration.support.ContentFixture;
import ru.dmitry.mediaportal.integration.support.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import ru.dmitry.mediaportal.service.JwtService;

import java.time.Instant;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class ProtectedRoutesTest extends IntegrationTest {
    private static final String CONTENT_ID = "00000000-0000-0000-0000-000000000001";
    private static final String ARTICLE = """
            {"type":"ARTICLE","title":"Article","text":"Text","author":"Author",
             "publicationDate":"2026-10-20"}
            """;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtService jwtService;

    private ContentFixture content;

    @BeforeEach
    void setUpContent() {
        content = new ContentFixture(jdbc);
        content.clear();
    }

    @AfterEach
    void cleanContent() {
        content.clear();
    }

    @ParameterizedTest(name = "{0} {1}: {2}")
    @MethodSource("protectedRoutes")
    void rejectsRequestsWithoutValidToken(String method, String path, TokenCase tokenCase) throws Exception {
        String token = switch (tokenCase) {
            case MISSING -> null;
            case EXPIRED -> expiredToken();
            case MALFORMED -> "not-a-jwt";
            case USER -> jwtService.createToken("reader", "USER");
        };

        var response = requestJson(method, path, ARTICLE, token);

        assertThat(response.statusCode()).isEqualTo(tokenCase == TokenCase.USER ? 403 : 401);
        assertThat(response.body()).isEmpty();

        assertThat(content.allContent()).isEmpty();
        assertThat(content.allEpisodes()).isEmpty();
        assertThat(users.findAll()).isEmpty();
    }

    private static Stream<Arguments> protectedRoutes() {
        return Stream.of(
                        new Route("POST", "/api/content"),
                        new Route("PUT", "/api/content/" + CONTENT_ID),
                        new Route("DELETE", "/api/content/" + CONTENT_ID))
                .flatMap(route -> Stream.of(TokenCase.values())
                        .map(tokenCase -> Arguments.of(route.method(), route.path(), tokenCase)));
    }

    private String expiredToken() {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer("media-portal")
                .subject("editor")
                .issuedAt(now.minusSeconds(7200))
                .expiresAt(now.minusSeconds(3600))
                .claim("role", "USER")
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private record Route(String method, String path) {
    }

    private enum TokenCase {
        MISSING, EXPIRED, MALFORMED, USER
    }
}

package com.stockmarket.userservice.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockmarket.userservice.identity.IdentityProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** Reglas de arranque de la validación JWT (sin Docker). */
class SecurityConfigTest {

    private static final String SECRET = "local-dev-secret-change-me-0123456789abcdef";
    private static final IdentityProperties IDENTITY = new IdentityProperties(false, "user_id");

    private final SecurityConfig config = new SecurityConfig();

    private static MockEnvironment env(String... profiles) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profiles);
        return env;
    }

    @Test
    void hs256SecretIsRefusedOutsideLocalProfile() {
        JwtProperties props = new JwtProperties(null, SECRET, "iss", List.of("aud"));
        assertThatThrownBy(() -> config.jwtDecoder(props, IDENTITY, env()))
                .hasMessageContaining("JWT_JWK_SET_URI");
        assertThatThrownBy(() -> config.jwtDecoder(props, IDENTITY, env("prod")))
                .hasMessageContaining("JWT_JWK_SET_URI");
        assertThat(config.jwtDecoder(props, IDENTITY, env("local"))).isNotNull();
    }

    @Test
    void jwksModeWorksInAnyProfile() {
        JwtProperties props = new JwtProperties("https://auth.example.invalid/jwks.json", null, "iss", List.of("aud"));
        assertThat(config.jwtDecoder(props, IDENTITY, env())).isNotNull();
    }

    @Test
    void issuerAndAudiencesAreMandatory() {
        String jwks = "https://auth.example.invalid/jwks.json";
        assertThatThrownBy(() -> config.jwtDecoder(new JwtProperties(jwks, null, "", List.of("aud")), IDENTITY, env()))
                .hasMessageContaining("JWT_ISSUER");
        assertThatThrownBy(() -> config.jwtDecoder(new JwtProperties(jwks, null, "iss", List.of(" ")), IDENTITY, env()))
                .hasMessageContaining("JWT_AUDIENCES");
    }

    @Test
    void shortSecretIsRefused() {
        JwtProperties props = new JwtProperties(null, "short", "iss", List.of("aud"));
        assertThatThrownBy(() -> config.jwtDecoder(props, IDENTITY, env("local"))).hasMessageContaining("32 bytes");
    }
}

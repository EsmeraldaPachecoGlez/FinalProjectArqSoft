package com.stockmarket.userservice;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Configuración común en modo integración: sin perfil 'local', JWT RS256 validados contra un JWKS por HTTP y
 * PostgreSQL real (Testcontainers). Las subclases comparten el contexto de Spring y el contenedor.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(PostgresTestcontainersConfig.class)
abstract class IntegrationTestSupport {

    @DynamicPropertySource
    static void jwt(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwt.jwk-set-uri", TestJwks::jwkSetUri);
        registry.add("app.security.jwt.issuer", () -> TestJwks.ISSUER);
        registry.add("app.security.jwt.audiences", () -> "other-api," + TestJwks.AUDIENCE);
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected ObjectMapper mapper;

    @LocalServerPort
    protected int port;

    @BeforeEach
    void cleanDatabase() {
        jdbc.update("DELETE FROM user_identities");
        jdbc.update("DELETE FROM user_profiles");
    }

    protected ResultActions provision(String token, String issuer, String subject, String displayName)
            throws Exception {
        return mvc.perform(put("/internal/v1/users/by-identity")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                        "issuer", issuer, "subject", subject, "displayName", displayName))));
    }

    protected JsonNode json(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}

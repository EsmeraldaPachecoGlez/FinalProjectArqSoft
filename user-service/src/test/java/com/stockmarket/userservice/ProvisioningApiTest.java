package com.stockmarket.userservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** PUT /internal/v1/users/by-identity en modo integración (sub externo, userId generado por el backend). */
class ProvisioningApiTest extends IntegrationTestSupport {

    private static final String SUBJECT = "auth|new-user-42";

    @Test
    void requestWithoutTokenIsRejected() throws Exception {
        mvc.perform(put("/internal/v1/users/by-identity").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void endUserTokenWithoutProvisioningScopeGets403() throws Exception {
        provision(TestJwks.userToken("auth|attacker"), TestJwks.ISSUER, "auth|attacker", "Me")
                .andExpect(status().isForbidden())
                .andExpect(header().string("WWW-Authenticate", containsString("insufficient_scope")))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(count("user_profiles")).isZero();
    }

    @Test
    void endUserTokenWithOtherScopesGets403() throws Exception {
        String token = TestJwks.sign(TestJwks.claims("auth|attacker").claim("scope", "openid profile users:read"));
        provision(token, TestJwks.ISSUER, "auth|attacker", "Me").andExpect(status().isForbidden());
    }

    @Test
    void firstProvisioningReturns201AndRetryReturns200WithSameUserId() throws Exception {
        JsonNode first = json(provision(TestJwks.serviceToken(), TestJwks.ISSUER, SUBJECT, "  Nueva Usuaria ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.issuer").value(TestJwks.ISSUER))
                .andExpect(jsonPath("$.subject").value(SUBJECT))
                .andExpect(jsonPath("$.displayName").value("Nueva Usuaria")));
        String userId = first.get("userId").asText();
        UUID.fromString(userId);

        provision(TestJwks.serviceToken(), TestJwks.ISSUER, SUBJECT, "Nueva Usuaria")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId));

        assertThat(count("user_profiles")).isEqualTo(1);
        assertThat(count("user_identities")).isEqualTo(1);
    }

    @Test
    void retryKeepsDisplayNameEditedByUser() throws Exception {
        String userId = json(provision(TestJwks.serviceToken(), TestJwks.ISSUER, SUBJECT, "Nombre inicial")
                .andExpect(status().isCreated())).get("userId").asText();
        jdbc.update("UPDATE user_profiles SET display_name = 'Nombre editado' WHERE user_id = ?::uuid", userId);

        provision(TestJwks.serviceToken(), TestJwks.ISSUER, SUBJECT, "Nombre inicial")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.displayName").value("Nombre editado"));
    }

    @Test
    void provisionedUserCanReadOwnProfileWithAndWithoutUserIdClaim() throws Exception {
        String userId = json(provision(TestJwks.serviceToken(), TestJwks.ISSUER, SUBJECT, "Nueva Usuaria"))
                .get("userId").asText();

        // Antes de que el emisor configure el claim user_id: se resuelve por (iss, sub).
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + TestJwks.userToken(SUBJECT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId));
        // Después: el emisor incluye user_id (lo que usarán los demás módulos) y debe coincidir.
        String withClaim = TestJwks.sign(TestJwks.claims(SUBJECT).claim("user_id", userId));
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + withClaim))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId));
    }

    @Test
    void differentSubjectsGetDifferentUserIds() throws Exception {
        String a = json(provision(TestJwks.serviceToken(), TestJwks.ISSUER, "auth|a", "A")).get("userId").asText();
        String b = json(provision(TestJwks.serviceToken(), TestJwks.ISSUER, "auth|b", "B")).get("userId").asText();
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void unsupportedIssuerIsRejected() throws Exception {
        provision(TestJwks.serviceToken(), "https://other-idp.invalid", SUBJECT, "X")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("issuer"));
        assertThat(count("user_profiles")).isZero();
    }

    @Test
    void invalidBodyIsRejected() throws Exception {
        provision(TestJwks.serviceToken(), TestJwks.ISSUER, SUBJECT, "   ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("displayName"));
        provision(TestJwks.serviceToken(), TestJwks.ISSUER, SUBJECT, "x".repeat(101))
                .andExpect(status().isBadRequest());
    }

    @Test
    void malformedJsonIsRejected() throws Exception {
        mvc.perform(put("/internal/v1/users/by-identity")
                        .header("Authorization", "Bearer " + TestJwks.serviceToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    /** Altas simultáneas por HTTP real (servidor embebido) de la misma identidad; se repite para forzar carreras. */
    @RepeatedTest(5)
    void concurrentProvisioningCreatesExactlyOneProfile() throws Exception {
        int parallel = 16;
        HttpClient client = HttpClient.newHttpClient();
        String token = TestJwks.serviceToken();
        String body = mapper.writeValueAsString(Map.of(
                "issuer", TestJwks.ISSUER, "subject", "auth|race", "displayName", "Carrera"));
        CountDownLatch start = new CountDownLatch(1);

        List<Callable<HttpResponse<String>>> calls = new ArrayList<>();
        for (int i = 0; i < parallel; i++) {
            calls.add(() -> {
                start.await();
                return client.send(HttpRequest.newBuilder(
                                URI.create("http://localhost:" + port + "/internal/v1/users/by-identity"))
                        .header("Authorization", "Bearer " + token)
                        .header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString(body))
                        .build(), HttpResponse.BodyHandlers.ofString());
            });
        }
        ExecutorService pool = Executors.newFixedThreadPool(parallel);
        try {
            List<Future<HttpResponse<String>>> futures = new ArrayList<>();
            for (Callable<HttpResponse<String>> call : calls) {
                futures.add(pool.submit(call));
            }
            start.countDown();
            List<HttpResponse<String>> responses = new ArrayList<>();
            for (Future<HttpResponse<String>> f : futures) {
                responses.add(f.get());
            }

            Map<Integer, Long> byStatus = responses.stream()
                    .collect(Collectors.groupingBy(HttpResponse::statusCode, Collectors.counting()));
            assertThat(byStatus).containsEntry(201, 1L).containsEntry(200, (long) parallel - 1);
            Set<String> userIds = new java.util.HashSet<>();
            for (HttpResponse<String> r : responses) {
                userIds.add(mapper.readTree(r.body()).get("userId").asText());
            }
            assertThat(userIds).hasSize(1);
            assertThat(count("user_profiles")).isEqualTo(1);
            assertThat(count("user_identities")).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }
}

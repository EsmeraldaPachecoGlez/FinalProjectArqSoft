package com.stockmarket.userservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockmarket.userservice.provisioning.ProvisionUserRequest;
import com.stockmarket.userservice.provisioning.ProvisioningResult;
import com.stockmarket.userservice.provisioning.ProvisioningService;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** Contrato alternativo: el equipo acuerda que 'sub' ES el UUID interno (app.identity.subject-is-user-id=true). */
@TestPropertySource(properties = "app.identity.subject-is-user-id=true")
class SubjectIsUserIdModeTest extends IntegrationTestSupport {

    @Autowired
    ProvisioningService service;

    @Test
    void createdUserIdEqualsSubject() throws Exception {
        String sub = UUID.randomUUID().toString();
        provision(TestJwks.serviceToken(), TestJwks.ISSUER, sub, "Ana")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(sub));
        provision(TestJwks.serviceToken(), TestJwks.ISSUER, sub, "Ana")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(sub));

        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + TestJwks.userToken(sub)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(sub));
    }

    @Test
    void nonUuidSubjectIsRejectedOnProvisioningAndInTokens() throws Exception {
        provision(TestJwks.serviceToken(), TestJwks.ISSUER, "auth|123", "Ana")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("subject"));
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + TestJwks.userToken("auth|123")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void existingProfileWithoutLinkIsLinkedAndPreserved() throws Exception {
        // Perfil creado con el contrato 0.1.0 (sub = userId) antes de existir user_identities.
        UUID legacy = UUID.randomUUID();
        jdbc.update("INSERT INTO user_profiles (user_id, display_name) VALUES (?, 'Nombre previo')", legacy);

        provision(TestJwks.serviceToken(), TestJwks.ISSUER, legacy.toString(), "Otro nombre")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(legacy.toString()))
                .andExpect(jsonPath("$.displayName").value("Nombre previo"));
    }

    @Test
    void concurrentProvisioningOfSameSubjectCreatesOneProfile() throws Exception {
        String sub = UUID.randomUUID().toString();
        int parallel = 12;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(parallel);
        try {
            List<Future<ProvisioningResult>> futures = new ArrayList<>();
            for (int i = 0; i < parallel; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return service.provision(new ProvisionUserRequest(TestJwks.ISSUER, sub, "Carrera"));
                }));
            }
            start.countDown();
            int created = 0;
            for (Future<ProvisioningResult> f : futures) {
                ProvisioningResult r = f.get();
                assertThat(r.user().userId()).hasToString(sub);
                created += r.created() ? 1 : 0;
            }
            assertThat(created).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM user_profiles", Long.class)).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }
}

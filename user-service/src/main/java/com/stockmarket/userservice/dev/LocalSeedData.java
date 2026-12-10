package com.stockmarket.userservice.dev;

import com.stockmarket.userservice.security.JwtProperties;
import com.stockmarket.userservice.security.SecurityConfig;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * DATOS DE PRUEBA - SOLO PERFIL {@code local}. Se ejecuta en cada arranque, después de Flyway, y es idempotente
 * ({@code ON CONFLICT DO NOTHING}): no duplica perfiles ni sobrescribe cambios. No pasa por Flyway, así que no deja
 * rastro en {@code flyway_schema_history} y la misma base sirve con y sin el perfil local.
 */
@Component
@Profile(SecurityConfig.LOCAL_PROFILE)
public class LocalSeedData implements ApplicationRunner {

    public static final String ANA_SUBJECT = "local-ana";
    public static final String BRUNO_SUBJECT = "local-bruno";

    record Seed(UUID userId, String subject, String displayName) {
    }

    static final List<Seed> SEEDS = List.of(
            new Seed(UUID.fromString("11111111-1111-4111-8111-111111111111"), ANA_SUBJECT, "[PRUEBA] Ana Inversionista"),
            new Seed(UUID.fromString("22222222-2222-4222-8222-222222222222"), BRUNO_SUBJECT, "[PRUEBA] Bruno Trader"));

    private static final Logger log = LoggerFactory.getLogger(LocalSeedData.class);

    private final JdbcTemplate jdbc;
    private final JwtProperties jwt;

    public LocalSeedData(JdbcTemplate jdbc, JwtProperties jwt) {
        this.jdbc = jdbc;
        this.jwt = jwt;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int profiles = 0;
        int links = 0;
        for (Seed seed : SEEDS) {
            profiles += jdbc.update("""
                    INSERT INTO user_profiles (user_id, display_name) VALUES (?, ?)
                    ON CONFLICT (user_id) DO NOTHING""", seed.userId(), seed.displayName());
            links += jdbc.update("""
                    INSERT INTO user_identities (issuer, subject, user_id) VALUES (?, ?, ?)
                    ON CONFLICT DO NOTHING""", jwt.issuer(), seed.subject(), seed.userId());
        }
        log.info("Datos de prueba locales: {} perfiles y {} vinculaciones nuevas (iss={})", profiles, links, jwt.issuer());
    }
}

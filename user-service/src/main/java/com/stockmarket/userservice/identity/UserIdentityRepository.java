package com.stockmarket.userservice.identity;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Acceso a {@code user_identities}. SQL explícito para usar {@code ON CONFLICT} de PostgreSQL. */
@Repository
public class UserIdentityRepository {

    private final JdbcTemplate jdbc;

    public UserIdentityRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UUID> findUserId(String issuer, String subject) {
        return jdbc.query("SELECT user_id FROM user_identities WHERE issuer = ? AND subject = ?",
                rs -> rs.next() ? Optional.of(rs.getObject(1, UUID.class)) : Optional.<UUID>empty(),
                issuer, subject);
    }

    /**
     * Inserta la vinculación si (issuer, subject) no existe. Si otra transacción la está insertando, PostgreSQL
     * espera a que termine; si esa confirma, no se inserta nada.
     *
     * @return {@code true} si esta llamada creó la vinculación
     */
    public boolean insertIfAbsent(String issuer, String subject, UUID userId) {
        return jdbc.update("""
                INSERT INTO user_identities (issuer, subject, user_id) VALUES (?, ?, ?)
                ON CONFLICT (issuer, subject) DO NOTHING""", issuer, subject, userId) == 1;
    }
}

package com.stockmarket.userservice.flyway;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.flyway.FlywayConfigurationCustomizer;
import org.springframework.stereotype.Component;

/**
 * AJUSTE TEMPORAL DE TRANSICIÓN (versión 0.1.0 a 0.2.0).
 *
 * <p>En 0.1.0 los datos de prueba eran la migración repetible {@code R__local_test_users.sql}, ubicada en
 * {@code db/seed-local}, que solo el perfil local añadía a las {@code locations}. Las bases donde se aplicó guardan esa fila en
 * {@code flyway_schema_history}; como el script ya no existe, Flyway falla al validar ("applied migration not
 * resolved locally"). Por eso 0.1.0 necesitaba {@code ignore-migration-patterns: repeatable:missing}.
 *
 * <p>Ahora el patrón solo se relaja cuando se detecta exactamente esa fila heredada: no se borra historial ni datos
 * y las bases nuevas siguen validándose de forma estricta. Retirar esta clase cuando todas las bases del equipo
 * hayan ejecutado {@code flyway repair} (ver README, "Transición de bases 0.1.0").
 */
@Component
public class LegacyLocalSeedFlywayCustomizer implements FlywayConfigurationCustomizer {

    static final String LEGACY_SCRIPT = "R__local_test_users.sql";

    private static final Logger log = LoggerFactory.getLogger(LegacyLocalSeedFlywayCustomizer.class);

    @Override
    public void customize(FluentConfiguration configuration) {
        if (hasLegacySeedHistory(configuration.getDataSource(), configuration.getTable())) {
            log.warn("Base con historial heredado de {}: se ignora esa migración repetible ausente. "
                    + "Ejecute 'flyway repair' para completar la transición.", LEGACY_SCRIPT);
            configuration.ignoreMigrationPatterns("*:future", "repeatable:missing");
        }
    }

    static boolean hasLegacySeedHistory(DataSource dataSource, String table) {
        if (dataSource == null) {
            return false;
        }
        try (Connection c = dataSource.getConnection()) {
            try (PreparedStatement exists = c.prepareStatement("SELECT to_regclass(?) IS NOT NULL")) {
                exists.setString(1, table);
                try (ResultSet rs = exists.executeQuery()) {
                    if (!rs.next() || !rs.getBoolean(1)) {
                        return false;
                    }
                }
            }
            // 'table' viene de la configuración de Flyway, no de una entrada externa; se valida igualmente.
            if (!table.matches("[A-Za-z0-9_]+")) {
                return false;
            }
            // type = 'SQL' excluye las filas 'DELETE' que inserta 'flyway repair' al marcar la migración como borrada.
            try (PreparedStatement ps = c.prepareStatement("SELECT count(*) FROM " + table
                    + " WHERE version IS NULL AND type = 'SQL' AND script = ? AND success"
                    + " AND NOT EXISTS (SELECT 1 FROM " + table + " d WHERE d.type = 'DELETE' AND d.script = ?)")) {
                ps.setString(1, LEGACY_SCRIPT);
                ps.setString(2, LEGACY_SCRIPT);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() && rs.getLong(1) > 0;
                }
            }
        } catch (SQLException e) {
            log.debug("No se pudo inspeccionar el historial de Flyway", e);
            return false;
        }
    }
}

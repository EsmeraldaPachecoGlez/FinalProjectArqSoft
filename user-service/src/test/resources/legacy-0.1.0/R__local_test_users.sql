-- Reproduce la migración repetible R__local_test_users.sql de la versión 0.1.0 (db/seed-local). Solo se usa
-- en pruebas para recrear el historial de Flyway de las bases creadas con esa versión.
-- ============================================================================
-- DATOS DE PRUEBA - SOLO PERFIL 'local'. NO usar en otros entornos.
-- Se sustituirán por el aprovisionamiento real (ver docs/identity-contract.md).
-- ============================================================================
INSERT INTO user_profiles (user_id, display_name) VALUES
    ('11111111-1111-4111-8111-111111111111', '[PRUEBA] Ana Inversionista'),
    ('22222222-2222-4222-8222-222222222222', '[PRUEBA] Bruno Trader')
ON CONFLICT (user_id) DO NOTHING;

-- User Service: perfil de usuario.
-- user_id es el identificador interno del usuario y coincide con el claim 'sub' del JWT.
CREATE TABLE user_profiles (
    user_id      UUID         PRIMARY KEY,
    display_name VARCHAR(100) NOT NULL CHECK (length(btrim(display_name)) > 0),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Mantiene updated_at aunque la actualización venga de fuera de la aplicación.
CREATE FUNCTION user_profiles_touch_updated_at() RETURNS trigger AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_user_profiles_updated_at
    BEFORE UPDATE ON user_profiles
    FOR EACH ROW EXECUTE FUNCTION user_profiles_touch_updated_at();

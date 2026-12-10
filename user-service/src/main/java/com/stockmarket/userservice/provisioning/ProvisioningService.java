package com.stockmarket.userservice.provisioning;

import com.stockmarket.userservice.identity.IdentityProperties;
import com.stockmarket.userservice.identity.UserIdentityRepository;
import com.stockmarket.userservice.profile.UserProfile;
import com.stockmarket.userservice.profile.UserProfileRepository;
import com.stockmarket.userservice.security.JwtProperties;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Alta idempotente de perfil + vinculación (iss, sub) -> userId.
 *
 * <p>Concurrencia: primero se intenta insertar la vinculación con {@code ON CONFLICT DO NOTHING}. La clave primaria
 * (issuer, subject) hace que, entre altas simultáneas de la misma identidad, exactamente una inserte; las demás
 * esperan a que confirme y luego leen el userId ganador. El perfil solo se inserta si esta transacción ganó la
 * vinculación (la FK es diferida), así que nunca quedan perfiles huérfanos ni duplicados.
 *
 * <p>Reintentos: si la identidad ya existe no se modifica nada, por lo que se conserva el displayName actual.
 */
@Service
public class ProvisioningService {

    private final UserIdentityRepository identities;
    private final UserProfileRepository profiles;
    private final JdbcTemplate jdbc;
    private final JwtProperties jwtProps;
    private final IdentityProperties identityProps;

    public ProvisioningService(UserIdentityRepository identities, UserProfileRepository profiles, JdbcTemplate jdbc,
                               JwtProperties jwtProps, IdentityProperties identityProps) {
        this.identities = identities;
        this.profiles = profiles;
        this.jdbc = jdbc;
        this.jwtProps = jwtProps;
        this.identityProps = identityProps;
    }

    @Transactional
    public ProvisioningResult provision(ProvisionUserRequest request) {
        String issuer = request.issuer().trim();
        String subject = request.subject().trim();
        String displayName = request.displayName().strip();

        if (!issuer.equals(jwtProps.issuer())) {
            throw new RequestValidationException("issuer", "Emisor no admitido; se espera el emisor configurado");
        }
        if (displayName.isEmpty()) {
            throw new RequestValidationException("displayName", "No puede estar vacío");
        }
        UUID candidate = identityProps.subjectIsUserId() ? parseSubjectAsUserId(subject) : UUID.randomUUID();

        boolean created = false;
        UUID userId;
        if (identities.insertIfAbsent(issuer, subject, candidate)) {
            userId = candidate;
            // En modo sub = userId puede existir un perfil anterior sin vinculación: se conserva tal cual.
            created = jdbc.update("""
                    INSERT INTO user_profiles (user_id, display_name) VALUES (?, ?)
                    ON CONFLICT (user_id) DO NOTHING""", userId, displayName) == 1;
        } else {
            userId = identities.findUserId(issuer, subject)
                    .orElseThrow(() -> new IllegalStateException("Vinculación desaparecida durante el alta"));
        }

        UserProfile profile = profiles.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Vinculación sin perfil para userId=" + userId));
        return new ProvisioningResult(created, new ProvisionedUserResponse(userId, issuer, subject,
                profile.getDisplayName(), profile.getCreatedAt(), profile.getUpdatedAt()));
    }

    private static UUID parseSubjectAsUserId(String subject) {
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException e) {
            throw new RequestValidationException("subject",
                    "Con app.identity.subject-is-user-id=true el subject debe ser el UUID interno");
        }
    }
}

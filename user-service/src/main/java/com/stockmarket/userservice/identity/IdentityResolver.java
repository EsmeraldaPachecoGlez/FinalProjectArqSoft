package com.stockmarket.userservice.identity;

import com.stockmarket.userservice.profile.UserProfileNotFoundException;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Obtiene el userId interno a partir de un JWT ya validado (firma, exp, iss, aud).
 *
 * <ol>
 *   <li>Con {@code app.identity.subject-is-user-id=true}, {@code sub} debe ser un UUID (si no: 401).</li>
 *   <li>Busca la vinculación (iss, sub). Si no existe, la identidad es válida pero no tiene perfil: 404.</li>
 *   <li>Si el token trae el claim de userId, debe coincidir con la vinculación (si no: 401 IDENTITY_MISMATCH).</li>
 * </ol>
 * Solo se aplica a rutas de usuario final; los tokens de servicio (cuyo {@code sub} es el client id) no pasan por aquí.
 */
@Component
public class IdentityResolver {

    private final UserIdentityRepository identities;
    private final IdentityProperties props;

    public IdentityResolver(UserIdentityRepository identities, IdentityProperties props) {
        this.identities = identities;
        this.props = props;
    }

    public UUID resolveUserId(Jwt jwt) {
        String issuer = jwt.getClaimAsString("iss");
        String subject = jwt.getSubject();
        if (props.subjectIsUserId() && !isUuid(subject)) {
            throw new InvalidIdentityException("UNAUTHENTICATED", "El claim 'sub' debe ser el UUID interno");
        }
        UUID linked = identities.findUserId(issuer, subject)
                .orElseThrow(UserProfileNotFoundException::new);

        String claimed = jwt.getClaimAsString(props.userIdClaim());
        if (claimed != null && !UUID.fromString(claimed).equals(linked)) {
            throw new InvalidIdentityException("IDENTITY_MISMATCH", "El claim '" + props.userIdClaim()
                    + "' no coincide con el usuario vinculado a (iss, sub)");
        }
        return linked;
    }

    private static boolean isUuid(String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}

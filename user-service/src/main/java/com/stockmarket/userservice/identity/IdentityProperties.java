package com.stockmarket.userservice.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Contrato de identidad (prefijo {@code app.identity}).
 *
 * <ul>
 *   <li>{@code subjectIsUserId}: {@code true} si el equipo acuerda que {@code sub} ES el UUID interno. Entonces
 *       {@code sub} debe ser UUID y el alta crea el perfil con {@code userId = sub}. Con {@code false} (valor por
 *       defecto) {@code sub} es un identificador externo y el backend genera el {@code userId}.</li>
 *   <li>{@code userIdClaim}: nombre del claim opcional con el UUID interno que el emisor incluye tras el alta.</li>
 * </ul>
 * En ambos modos la identidad se resuelve con la vinculación única {@code (iss, sub) -> userId}.
 */
@ConfigurationProperties(prefix = "app.identity")
public record IdentityProperties(@DefaultValue("false") boolean subjectIsUserId,
                                 @DefaultValue("user_id") String userIdClaim) {
}

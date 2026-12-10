package com.stockmarket.userservice.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Permisos (prefijo {@code app.security}). {@code provisioningScope} es el valor que debe aparecer en el claim
 * {@code scope}/{@code scp} del token de servicio para llamar a la ruta interna de aprovisionamiento.
 */
@ConfigurationProperties(prefix = "app.security")
public record AuthorizationProperties(@DefaultValue("users:provision") String provisioningScope) {

    public String provisioningAuthority() {
        return "SCOPE_" + provisioningScope;
    }
}

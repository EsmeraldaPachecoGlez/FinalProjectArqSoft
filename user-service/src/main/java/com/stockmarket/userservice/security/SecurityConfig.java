package com.stockmarket.userservice.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockmarket.userservice.error.ProblemResponses;
import com.stockmarket.userservice.identity.IdentityProperties;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.util.StringUtils;

@Configuration
public class SecurityConfig {

    /** Único perfil en el que se acepta el secreto HS256 compartido. */
    public static final String LOCAL_PROFILE = "local";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            AuthorizationProperties authz,
                                            AuthenticationEntryPoint entryPoint,
                                            AccessDeniedHandler accessDeniedHandler) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        // Solo existe con el perfil 'local' (ver DevTokenController). En otros perfiles responde 404.
                        .requestMatchers(HttpMethod.POST, "/dev/tokens").permitAll()
                        // Rutas internas entre servicios: requieren el permiso de aprovisionamiento.
                        .requestMatchers("/internal/v1/users/**").hasAuthority(authz.provisioningAuthority())
                        .requestMatchers("/internal/**").denyAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(rs -> rs
                        .jwt(jwt -> { })
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    @Bean
    JwtDecoder jwtDecoder(JwtProperties props, IdentityProperties identity, Environment env) {
        if (!StringUtils.hasText(props.issuer())) {
            throw new IllegalStateException("Configure JWT_ISSUER: el claim 'iss' siempre se valida");
        }
        if (props.audiences().isEmpty()) {
            throw new IllegalStateException("Configure JWT_AUDIENCES: el claim 'aud' siempre se valida");
        }

        NimbusJwtDecoder decoder;
        if (props.usesJwkSet()) {
            decoder = NimbusJwtDecoder.withJwkSetUri(props.jwkSetUri())
                    .jwsAlgorithm(SignatureAlgorithm.RS256)
                    .build();
        } else if (env.acceptsProfiles(Profiles.of(LOCAL_PROFILE))) {
            decoder = NimbusJwtDecoder.withSecretKey(hmacKey(props))
                    .macAlgorithm(MacAlgorithm.HS256)
                    .build();
        } else {
            throw new IllegalStateException("Configure JWT_JWK_SET_URI. JWT_SECRET (HS256) solo se acepta con el perfil '"
                    + LOCAL_PROFILE + "'");
        }

        List<OAuth2TokenValidator<Jwt>> validators = new ArrayList<>();
        // Firma la valida el decoder; aquí: exp/nbf (60 s de tolerancia) + iss exacto.
        validators.add(JwtValidators.createDefaultWithIssuer(props.issuer()));
        validators.add(new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                aud -> aud != null && aud.stream().anyMatch(props.audiences()::contains)));
        validators.add(new JwtClaimValidator<String>(JwtClaimNames.SUB, StringUtils::hasText));
        validators.add(new UserIdClaimValidator(identity.userIdClaim()));
        // 'sub' = UUID (modo subject-is-user-id) se comprueba en IdentityResolver, no aquí: los tokens de
        // servicio llevan como 'sub' el client id y deben poder llamar a la ruta interna.
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(validators));
        return decoder;
    }

    /** Clave HS256 derivada del secreto configurado (solo perfil local). */
    public static SecretKey hmacKey(JwtProperties props) {
        if (!StringUtils.hasText(props.secret())) {
            throw new IllegalStateException(
                    "Configure JWT_JWK_SET_URI (integración) o JWT_SECRET (solo perfil local)");
        }
        byte[] bytes = props.secret().getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET debe tener al menos 32 bytes para HS256");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    /** 401 en formato Problem Details, conservando la cabecera WWW-Authenticate (RFC 6750). */
    @Bean
    AuthenticationEntryPoint problemAuthenticationEntryPoint(ObjectMapper mapper) {
        BearerTokenAuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();
        return (request, response, ex) -> {
            bearer.commence(request, response, ex);
            ProblemResponses.write(mapper, request, response, HttpStatus.UNAUTHORIZED,
                    "UNAUTHENTICATED", "Se requiere un token Bearer válido");
        };
    }

    /** 403 en formato Problem Details (WWW-Authenticate: Bearer error="insufficient_scope"). */
    @Bean
    AccessDeniedHandler problemAccessDeniedHandler(ObjectMapper mapper) {
        BearerTokenAccessDeniedHandler bearer = new BearerTokenAccessDeniedHandler();
        return (request, response, ex) -> {
            bearer.handle(request, response, ex);
            ProblemResponses.write(mapper, request, response, HttpStatus.FORBIDDEN,
                    "FORBIDDEN", "El token no tiene el permiso requerido para este recurso");
        };
    }
}

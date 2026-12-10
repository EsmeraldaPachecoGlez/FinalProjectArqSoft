package com.stockmarket.userservice.profile;

import com.stockmarket.userservice.identity.IdentityResolver;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API pública de cara al cliente. */
@RestController
@RequestMapping("/api/v1/users")
public class UserProfileController {

    private final IdentityResolver identityResolver;
    private final UserProfileService service;

    public UserProfileController(IdentityResolver identityResolver, UserProfileService service) {
        this.identityResolver = identityResolver;
        this.service = service;
    }

    /** Perfil de la persona autenticada. La identidad se obtiene solo del JWT validado. */
    @GetMapping(path = "/me", produces = MediaType.APPLICATION_JSON_VALUE)
    public UserProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
        return service.getProfile(identityResolver.resolveUserId(jwt));
    }
}

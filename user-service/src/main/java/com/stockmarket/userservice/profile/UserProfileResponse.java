package com.stockmarket.userservice.profile;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Representación pública del perfil (esquema {@code UserProfile} en OpenAPI). */
public record UserProfileResponse(
        UUID userId,
        String displayName,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    static UserProfileResponse from(UserProfile profile) {
        return new UserProfileResponse(
                profile.getUserId(),
                profile.getDisplayName(),
                profile.getCreatedAt(),
                profile.getUpdatedAt());
    }
}

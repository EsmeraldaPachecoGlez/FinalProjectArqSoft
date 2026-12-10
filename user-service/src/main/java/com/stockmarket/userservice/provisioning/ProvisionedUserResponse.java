package com.stockmarket.userservice.provisioning;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Respuesta del alta interna (esquema {@code ProvisionedUser}). */
public record ProvisionedUserResponse(
        UUID userId,
        String issuer,
        String subject,
        String displayName,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {
}

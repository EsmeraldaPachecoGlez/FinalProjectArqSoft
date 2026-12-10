package com.stockmarket.userservice.provisioning;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de {@code PUT /internal/v1/users/by-identity} (esquema {@code ProvisionUserRequest}). */
public record ProvisionUserRequest(
        @NotBlank @Size(max = 255) String issuer,
        @NotBlank @Size(max = 255) String subject,
        @NotBlank @Size(max = 100) String displayName) {
}

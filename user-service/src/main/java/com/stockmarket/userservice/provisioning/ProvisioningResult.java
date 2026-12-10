package com.stockmarket.userservice.provisioning;

/** @param created {@code true} si esta llamada creó el perfil (201); {@code false} si ya existía (200). */
public record ProvisioningResult(boolean created, ProvisionedUserResponse user) {
}

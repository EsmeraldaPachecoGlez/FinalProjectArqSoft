package com.stockmarket.userservice.provisioning;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API interna entre servicios. Requiere un JWT de servicio con el scope de aprovisionamiento
 * (ver {@code SecurityConfig}); un token de usuario final sin ese scope recibe 403.
 */
@RestController
@RequestMapping("/internal/v1/users")
public class ProvisioningController {

    private final ProvisioningService service;

    public ProvisioningController(ProvisioningService service) {
        this.service = service;
    }

    @PutMapping(path = "/by-identity", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ProvisionedUserResponse> provision(@Valid @RequestBody ProvisionUserRequest request) {
        ProvisioningResult result = service.provision(request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.user());
    }
}

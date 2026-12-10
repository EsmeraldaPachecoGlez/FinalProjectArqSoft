package com.stockmarket.userservice.profile;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserProfileService {

    private final UserProfileRepository repository;

    public UserProfileService(UserProfileRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        return repository.findById(userId)
                .map(UserProfileResponse::from)
                .orElseThrow(UserProfileNotFoundException::new);
    }
}

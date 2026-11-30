package com.aistudyguide.dto.response;

import com.aistudyguide.entity.auth.User;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String username, String displayName, String role, Integer grade, boolean hasEmail,
                           Instant createdAt) {
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getDisplayName(),
                user.getRole().name(), user.getGrade(),
                user.getEmail() != null, user.getCreatedAt());
    }
}

package com.aistudyguide.dto.response;

import com.aistudyguide.entity.auth.User;
import java.time.Instant;
import java.util.UUID;

/**
 * The signed-in user's profile. {@code profileComplete} is false for a student who has not chosen a grade yet;
 * the frontend then sends them to the profile step before anything else.
 */
public record UserResponse(UUID id, String username, String displayName, String role, Integer grade, boolean hasEmail,
                           Instant createdAt, boolean profileComplete) {
    public static UserResponse from(User user) {
        boolean profileComplete = user.getRole() != User.Role.STUDENT || user.getGrade() != null;
        return new UserResponse(user.getId(), user.getUsername(), user.getDisplayName(),
                user.getRole().name(), user.getGrade(),
                user.getEmail() != null, user.getCreatedAt(), profileComplete);
    }
}

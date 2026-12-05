package com.devpilot.identity.dto;

import java.util.UUID;

import com.devpilot.identity.entity.User;

public record UserProfile(UUID id, String email, String displayName) {

    public static UserProfile from(User user) {
        return new UserProfile(user.getId(), user.getEmail(), user.getDisplayName());
    }
}

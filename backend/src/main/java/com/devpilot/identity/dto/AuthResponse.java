package com.devpilot.identity.dto;

public record AuthResponse(
        String tokenType,
        String accessToken,
        long accessTokenExpiresIn,
        String refreshToken,
        UserProfile user
) {
}

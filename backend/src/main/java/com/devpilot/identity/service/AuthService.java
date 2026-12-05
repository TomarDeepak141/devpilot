package com.devpilot.identity.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.devpilot.identity.dto.AuthResponse;
import com.devpilot.identity.dto.UserProfile;
import com.devpilot.identity.entity.RefreshToken;
import com.devpilot.identity.entity.User;
import com.devpilot.identity.exception.EmailAlreadyRegisteredException;
import com.devpilot.identity.exception.InvalidCredentialsException;
import com.devpilot.identity.exception.InvalidRefreshTokenException;
import com.devpilot.identity.repository.RefreshTokenRepository;
import com.devpilot.identity.repository.UserRepository;

@Service
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenHasher refreshTokenHasher;
    private final long refreshTokenDays;

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            RefreshTokenHasher refreshTokenHasher,
            @Value("${app.security.jwt.refresh-token-days:30}") long refreshTokenDays
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokenHasher = refreshTokenHasher;
        if (refreshTokenDays < 1) {
            throw new IllegalArgumentException("Refresh token lifetime must be positive.");
        }
        this.refreshTokenDays = refreshTokenDays;
    }

    @Transactional
    public AuthResponse register(String email, String displayName, String rawPassword) {
        String normalizedEmail = normalizeEmail(email);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new EmailAlreadyRegisteredException();
        }
        User user;
        try {
            user = userRepository.saveAndFlush(
                    new User(normalizedEmail, passwordEncoder.encode(rawPassword), displayName.trim()));
        } catch (DataIntegrityViolationException exception) {
            // The unique database index also protects against concurrent registrations.
            throw new EmailAlreadyRegisteredException();
        }
        return issueTokenPair(user);
    }

    @Transactional
    public AuthResponse login(String email, String rawPassword) {
        User user = userRepository.findByEmailIgnoreCase(normalizeEmail(email))
                .filter(candidate -> passwordEncoder.matches(rawPassword, candidate.getPasswordHash()))
                .orElseThrow(InvalidCredentialsException::new);
        return issueTokenPair(user);
    }

    @Transactional
    public AuthResponse refresh(String rawRefreshToken) {
        String tokenHash = refreshTokenHasher.hash(rawRefreshToken);
        RefreshToken current = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(InvalidRefreshTokenException::new);

        Instant now = Instant.now();
        if (!current.isUsableAt(now)) {
            throw new InvalidRefreshTokenException();
        }

        current.revoke(now);
        refreshTokenRepository.save(current);
        return issueTokenPair(current.getUser());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenRepository.findByTokenHashForUpdate(refreshTokenHasher.hash(rawRefreshToken))
                .filter(token -> token.isUsableAt(Instant.now()))
                .ifPresent(token -> {
                    token.revoke(Instant.now());
                    refreshTokenRepository.save(token);
                });
    }

    @Transactional(readOnly = true)
    public UserProfile getProfile(UUID userId) {
        return userRepository.findById(userId)
                .map(UserProfile::from)
                .orElseThrow(InvalidCredentialsException::new);
    }

    private AuthResponse issueTokenPair(User user) {
        byte[] randomBytes = new byte[64];
        SECURE_RANDOM.nextBytes(randomBytes);
        String rawRefreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        Instant expiresAt = Instant.now().plus(refreshTokenDays, ChronoUnit.DAYS);

        refreshTokenRepository.save(new RefreshToken(
                user, refreshTokenHasher.hash(rawRefreshToken), expiresAt));

        return new AuthResponse(
                "Bearer",
                jwtTokenService.generateAccessToken(user.getId(), user.getEmail()),
                jwtTokenService.getAccessTokenExpiresInSeconds(),
                rawRefreshToken,
                UserProfile.from(user)
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}

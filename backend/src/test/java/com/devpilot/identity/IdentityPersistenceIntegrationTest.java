package com.devpilot.identity;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.devpilot.identity.entity.RefreshToken;
import com.devpilot.identity.entity.User;
import com.devpilot.identity.repository.RefreshTokenRepository;
import com.devpilot.identity.repository.UserRepository;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class IdentityPersistenceIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Test
    void flywayCreatesIdentitySchemaAndRepositoriesPersistEntities() {
        User user = userRepository.saveAndFlush(
                new User("deepak@example.com", "not-a-real-password-hash", "Deepak")
        );

        assertThat(user.getId()).isNotNull();
        assertThat(userRepository.findByEmailIgnoreCase("DEEPAK@example.com"))
                .get()
                .extracting(User::getDisplayName)
                .isEqualTo("Deepak");

        RefreshToken refreshToken = refreshTokenRepository.saveAndFlush(
                new RefreshToken(user, "a".repeat(64), Instant.now().plusSeconds(3600))
        );

        assertThat(refreshTokenRepository.findByTokenHash("a".repeat(64))).isPresent();
        assertThat(refreshTokenRepository.findAllByUser_IdAndRevokedAtIsNull(user.getId()))
                .hasSize(1);

        refreshToken.revoke(Instant.now());
        refreshTokenRepository.saveAndFlush(refreshToken);

        assertThat(refreshTokenRepository.findAllByUser_IdAndRevokedAtIsNull(user.getId()))
                .isEmpty();
    }
}

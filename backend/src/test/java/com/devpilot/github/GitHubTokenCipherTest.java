package com.devpilot.github;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Base64;

import org.junit.jupiter.api.Test;

import com.devpilot.github.service.GitHubTokenCipher;

class GitHubTokenCipherTest {
    private final String key = Base64.getEncoder().encodeToString(
            "devpilot-github-token-encryption-key".getBytes(java.nio.charset.StandardCharsets.UTF_8));

    @Test
    void encryptsAndDecryptsTokenWithoutStoringPlaintext() {
        GitHubTokenCipher cipher = new GitHubTokenCipher(key);
        String token = "gho_example_sensitive_access_token";

        String encrypted = cipher.encrypt(token);

        assertNotEquals(token, encrypted);
        assertEquals(token, cipher.decrypt(encrypted));
    }

    @Test
    void usesRandomNonceForEachEncryption() {
        GitHubTokenCipher cipher = new GitHubTokenCipher(key);
        String first = cipher.encrypt("same-token");
        String second = cipher.encrypt("same-token");

        assertNotEquals(first, second);
    }

    @Test
    void rejectsIncorrectEncryptionKeyLength() {
        GitHubTokenCipher cipher = new GitHubTokenCipher(Base64.getEncoder().encodeToString(new byte[16]));

        assertThrows(IllegalStateException.class, () -> cipher.encrypt("token"));
    }
}

-- Keep the fixed-length SHA-256 value constrained by the CHECK, while mapping it as VARCHAR in JPA.
ALTER TABLE refresh_tokens
    ALTER COLUMN token_hash TYPE VARCHAR(64);

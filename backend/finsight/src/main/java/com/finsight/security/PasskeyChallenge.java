package com.finsight.security;

// A short-lived, in-memory challenge issued during passkey registration or login.
// Not persisted: it only needs to survive the few seconds between "start" and "finish".

import java.time.Instant;

public class PasskeyChallenge {

    private final String challenge;
    private final String email;
    private final Instant expiresAt;

    public PasskeyChallenge(String challenge, String email, Instant expiresAt) {
        this.challenge = challenge;
        this.email = email;
        this.expiresAt = expiresAt;
    }

    public String getChallenge() {
        return challenge;
    }

    public String getEmail() {
        return email;
    }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }
}

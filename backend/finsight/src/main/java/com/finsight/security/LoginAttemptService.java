package com.finsight.security;

// Slows down password guessing: after 5 wrong passwords for the same email
// within 15 minutes, that email is blocked from signing in for 15 minutes.

import com.finsight.exceptions.TooManyLoginAttemptsException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class LoginAttemptService {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    static final Duration LOCK = Duration.ofMinutes(15);

    private final Clock clock;
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    public LoginAttemptService() {
        this(Clock.systemUTC());
    }

    /** Lets tests control the time. */
    LoginAttemptService(Clock clock) {
        this.clock = clock;
    }

    /** Throws if this email is currently blocked. Call before checking the password. */
    public void checkNotLocked(String email) {
        Attempts a = attempts.get(key(email));
        if (a != null && a.lockedUntil != null && clock.instant().isBefore(a.lockedUntil)) {
            throw new TooManyLoginAttemptsException();
        }
    }

    public void recordFailure(String email) {
        Instant now = clock.instant();
        attempts.compute(key(email), (k, a) -> {
            if (a == null || isExpired(a, now)) {
                a = new Attempts(now);
            }
            a.failures++;
            if (a.failures >= MAX_FAILURES) {
                a.lockedUntil = now.plus(LOCK);
            }
            return a;
        });
    }

    public void recordSuccess(String email) {
        attempts.remove(key(email));
    }

    /** Clears old entries every 10 minutes so memory doesn't keep growing. */
    @Scheduled(fixedRate = 600_000)
    public void removeExpired() {
        Instant now = clock.instant();
        attempts.entrySet().removeIf(e -> isExpired(e.getValue(), now));
    }

    private boolean isExpired(Attempts a, Instant now) {
        if (a.lockedUntil != null) {
            return !now.isBefore(a.lockedUntil);
        }
        return now.isAfter(a.windowStart.plus(WINDOW));
    }

    private String key(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static final class Attempts {
        private final Instant windowStart;
        private volatile int failures;
        private volatile Instant lockedUntil;

        private Attempts(Instant windowStart) {
            this.windowStart = windowStart;
        }
    }
}

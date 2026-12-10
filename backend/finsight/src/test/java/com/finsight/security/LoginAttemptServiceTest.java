package com.finsight.security;

import com.finsight.exceptions.TooManyLoginAttemptsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LoginAttemptServiceTest {

    /** A clock the test can move forward. */
    static class TestClock extends Clock {
        private Instant now = Instant.parse("2026-12-10T10:00:00Z");

        void advance(Duration d) { now = now.plus(d); }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private TestClock clock;
    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        clock = new TestClock();
        service = new LoginAttemptService(clock);
    }

    @Test
    void fourFailuresDoNotLockTheAccount() {
        for (int i = 0; i < 4; i++) service.recordFailure("kev@example.com");

        assertDoesNotThrow(() -> service.checkNotLocked("kev@example.com"));
    }

    @Test
    void fiveFailuresLockTheAccount() {
        for (int i = 0; i < 5; i++) service.recordFailure("kev@example.com");

        assertThrows(TooManyLoginAttemptsException.class,
                () -> service.checkNotLocked("kev@example.com"));
    }

    @Test
    void lockEndsAfterFifteenMinutes() {
        for (int i = 0; i < 5; i++) service.recordFailure("kev@example.com");

        clock.advance(Duration.ofMinutes(15));

        assertDoesNotThrow(() -> service.checkNotLocked("kev@example.com"));
    }

    @Test
    void successfulLoginClearsFailures() {
        for (int i = 0; i < 4; i++) service.recordFailure("kev@example.com");
        service.recordSuccess("kev@example.com");
        service.recordFailure("kev@example.com");

        assertDoesNotThrow(() -> service.checkNotLocked("kev@example.com"));
    }

    @Test
    void emailCaseAndSpacesDoNotMatter() {
        for (int i = 0; i < 5; i++) service.recordFailure("  Kev@Example.com ");

        assertThrows(TooManyLoginAttemptsException.class,
                () -> service.checkNotLocked("kev@example.com"));
    }

    @Test
    void otherEmailsAreNotAffected() {
        for (int i = 0; i < 5; i++) service.recordFailure("kev@example.com");

        assertDoesNotThrow(() -> service.checkNotLocked("someone@example.com"));
    }
}

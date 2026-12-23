package com.sk.usermanager.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LoginAttemptServiceTest {

    /** A clock the test can move forward. */
    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-22T12:00:00Z");

        void advance(Duration d) { now = now.plus(d); }

        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    MutableClock clock;
    LoginAttemptService service;

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        service = new LoginAttemptService(
                new AppSecurityProperties("admin", "a-long-enough-password", 3, Duration.ofMinutes(5)), clock);
    }

    private void fail(String user, int times) {
        for (int i = 0; i < times; i++) service.recordFailure(user);
    }

    @Test
    void locksOnlyAfterTheConfiguredNumberOfFailures() {
        fail("admin", 2);
        assertThat(service.isLocked("admin")).isFalse();
        fail("admin", 1);
        assertThat(service.isLocked("admin")).isTrue();
    }

    @Test
    void unlocksAfterTheLockDuration() {
        fail("admin", 3);
        clock.advance(Duration.ofMinutes(4));
        assertThat(service.isLocked("admin")).isTrue();
        clock.advance(Duration.ofMinutes(2));
        assertThat(service.isLocked("admin")).isFalse();
    }

    @Test
    void anotherWrongPasswordWhileLockedExtendsTheLock() {
        fail("admin", 3);
        clock.advance(Duration.ofMinutes(4));
        service.recordFailure("admin");
        clock.advance(Duration.ofMinutes(4));
        assertThat(service.isLocked("admin")).isTrue();
    }

    @Test
    void successClearsTheCounter() {
        fail("admin", 2);
        service.recordSuccess("admin");
        fail("admin", 2);
        assertThat(service.isLocked("admin")).isFalse();
    }

    @Test
    void usernamesAreCaseInsensitiveAndIndependent() {
        fail("ADMIN", 3);
        assertThat(service.isLocked("admin")).isTrue();
        assertThat(service.isLocked("someone-else")).isFalse();
        assertThat(service.isLocked(null)).isFalse();
    }

    @Test
    void afterTheLockExpiresTheCounterStartsFromZero() {
        fail("admin", 3);
        clock.advance(Duration.ofMinutes(6));
        assertThat(service.isLocked("admin")).isFalse();
        fail("admin", 2);
        assertThat(service.isLocked("admin")).isFalse();
    }
}

package com.sk.usermanager.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Slows down password guessing: after {@code maxFailedAttempts} wrong passwords in a row the account is locked
 * for {@code lockDuration} (counted from the last wrong attempt). A correct login clears the counter.
 * State is in memory, so it resets when the app restarts.
 */
@Component
public class LoginAttemptService {

    private record Attempts(int failures, Instant last) {
    }

    private final ConcurrentHashMap<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final AppSecurityProperties props;
    private final Clock clock;

    public LoginAttemptService(AppSecurityProperties props, Clock clock) {
        this.props = props;
        this.clock = clock;
    }

    public void recordFailure(String username) {
        attempts.merge(key(username), new Attempts(1, clock.instant()),
                (old, ignored) -> new Attempts(old.failures() + 1, clock.instant()));
    }

    public void recordSuccess(String username) {
        attempts.remove(key(username));
    }

    public boolean isLocked(String username) {
        Attempts current = attempts.get(key(username));
        if (current == null || current.failures() < props.maxFailedAttempts()) {
            return false;
        }
        if (current.last().plus(props.lockDuration()).isAfter(clock.instant())) {
            return true;
        }
        attempts.remove(key(username), current); // lock expired
        return false;
    }

    /** Forgets everything (used by tests). */
    public void clearAll() {
        attempts.clear();
    }

    private static String key(String username) {
        return username == null ? "" : username.toLowerCase(Locale.ROOT);
    }
}

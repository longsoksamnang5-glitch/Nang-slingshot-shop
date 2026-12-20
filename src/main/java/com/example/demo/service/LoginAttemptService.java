package com.example.demo.service;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LoginAttemptService {

    private static final int MAX_FAILURES = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private final ConcurrentHashMap<String, Attempts> attemptsByKey = new ConcurrentHashMap<>();

    public void recordFailure(String key) {
        Instant now = Instant.now();
        attemptsByKey.compute(key, (ignored, current) -> {
            if (current == null || current.windowStartedAt().plus(WINDOW).isBefore(now)) {
                return new Attempts(1, now);
            }
            return new Attempts(current.failures() + 1, current.windowStartedAt());
        });
    }

    public void recordSuccess(String key) {
        attemptsByKey.remove(key);
    }

    public static String key(String remoteAddress, String identifier) {
        return remoteAddress + ":" + (identifier == null ? "" : identifier.trim().toLowerCase(Locale.ROOT));
    }

    public boolean isBlocked(String key) {
        Attempts attempts = attemptsByKey.get(key);
        if (attempts == null) {
            return false;
        }
        if (attempts.windowStartedAt().plus(WINDOW).isBefore(Instant.now())) {
            attemptsByKey.remove(key, attempts);
            return false;
        }
        return attempts.failures() >= MAX_FAILURES;
    }

    private record Attempts(int failures, Instant windowStartedAt) {
    }
}

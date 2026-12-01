package com.Support.Ticket.Management.System.Security;

import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class RateLimitService {
    private static final int MAX_TRACKED_CLIENTS = 10_000;
    private final int registrationLimit;
    private final long registrationWindowNanos;
    private final int loginLimit;
    private final long loginWindowNanos;
    private final int refreshLimit;
    private final long refreshWindowNanos;
    private final Map<String, AttemptWindow> windows = new LinkedHashMap<>(16, 0.75f, true);

    public RateLimitService(
            @Value("${app.security.rate-limit.registration-attempts-per-hour:5}") int registrationLimit,
            @Value("${app.security.rate-limit.login-attempts-per-15-minutes:10}") int loginLimit,
            @Value("${app.security.rate-limit.refresh-requests-per-minute:30}") int refreshLimit) {
        this.registrationLimit = Math.max(1, registrationLimit);
        this.registrationWindowNanos = Duration.ofHours(1).toNanos();
        this.loginLimit = Math.max(1, loginLimit);
        this.loginWindowNanos = Duration.ofMinutes(15).toNanos();
        this.refreshLimit = Math.max(1, refreshLimit);
        this.refreshWindowNanos = Duration.ofMinutes(1).toNanos();
    }

    public synchronized RateLimitDecision tryConsume(String clientAddress, String path) {
        int limit = limitFor(path);
        long durationNanos = windowFor(path);
        long now = System.nanoTime();
        String key = (clientAddress == null ? "unknown" : clientAddress) + ":" + path;
        AttemptWindow current = windows.get(key);

        if (current != null && now - current.startedAt < current.durationNanos) {
            if (current.attempts >= current.limit) {
                return denied(current, now);
            }
            current.attempts++;
            return new RateLimitDecision(true, 0L);
        }

        if (current == null && windows.size() >= MAX_TRACKED_CLIENTS) {
            removeExpiredWindows(now);
            if (windows.size() >= MAX_TRACKED_CLIENTS) {
                return new RateLimitDecision(false, 60L);
            }
        }

        windows.put(key, new AttemptWindow(now, durationNanos, limit));
        return new RateLimitDecision(true, 0L);
    }

    public synchronized void resetAll() {
        windows.clear();
    }

    private int limitFor(String path) {
        return switch (path) {
            case "/api/auth/register" -> registrationLimit;
            case "/api/auth/login" -> loginLimit;
            default -> refreshLimit;
        };
    }

    private long windowFor(String path) {
        return switch (path) {
            case "/api/auth/register" -> registrationWindowNanos;
            case "/api/auth/login" -> loginWindowNanos;
            default -> refreshWindowNanos;
        };
    }

    private RateLimitDecision denied(AttemptWindow window, long now) {
        long remainingNanos = window.startedAt + window.durationNanos - now;
        long retryAfterSeconds = Math.max(1L, (remainingNanos + 999_999_999L) / 1_000_000_000L);
        return new RateLimitDecision(false, retryAfterSeconds);
    }

    private void removeExpiredWindows(long now) {
        Iterator<AttemptWindow> iterator = windows.values().iterator();
        while (iterator.hasNext()) {
            AttemptWindow window = iterator.next();
            if (now - window.startedAt >= window.durationNanos) {
                iterator.remove();
            }
        }
    }

    private static final class AttemptWindow {
        private final long startedAt;
        private final long durationNanos;
        private final int limit;
        private int attempts = 1;

        private AttemptWindow(long startedAt, long durationNanos, int limit) {
            this.startedAt = startedAt;
            this.durationNanos = durationNanos;
            this.limit = limit;
        }
    }

    public record RateLimitDecision(boolean allowed, long retryAfterSeconds) {}
}

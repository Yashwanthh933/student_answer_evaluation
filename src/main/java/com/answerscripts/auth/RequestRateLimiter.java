package com.answerscripts.auth;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.scheduling.annotation.Scheduled;

public class RequestRateLimiter {

    private final RateLimitProperties properties;
    private final ConcurrentHashMap<String, BucketState> buckets = new ConcurrentHashMap<>();

    public RequestRateLimiter(RateLimitProperties properties) {
        this.properties = properties;
    }

    public Decision login(String remoteAddress) {
        String client = remoteAddress == null || remoteAddress.isBlank() ? "unknown" : remoteAddress;
        return consume("login:" + client, properties.login().maxAttempts(), properties.login().window());
    }

    public Decision bulk(String operation, String username) {
        String user = username == null || username.isBlank() ? "unknown" : username;
        return consume("bulk:" + operation + ":" + user,
                properties.bulk().maxRequests(), properties.bulk().window());
    }

    @Scheduled(fixedDelayString = "${rate-limit.cleanup-interval:1m}")
    public void removeExpiredBuckets() {
        long now = System.nanoTime();
        buckets.forEach((key, entry) -> buckets.computeIfPresent(key, (ignored, current) -> {
            if (current != entry) return current;
            return now - current.lastAccessNanos >= current.windowNanos ? null : current;
        }));
    }

    private Decision consume(String key, int capacity, Duration window) {
        long now = System.nanoTime();
        AtomicReference<Decision> decision = new AtomicReference<>();
        buckets.compute(key, (ignored, existing) -> {
            BucketState entry = existing == null ? new BucketState(window) : existing;
            entry.lastAccessNanos = now;
            decision.set(entry.consume(now, capacity));
            return entry;
        });
        return decision.get();
    }

    private static long retryAfterSeconds(long nanos) {
        long seconds = TimeUnit.NANOSECONDS.toSeconds(nanos);
        return Math.max(1, seconds + (TimeUnit.SECONDS.toNanos(seconds) < nanos ? 1 : 0));
    }

    private static final class BucketState {
        private final Deque<Long> requests = new ArrayDeque<>();
        private final long windowNanos;
        private volatile long lastAccessNanos;

        private BucketState(Duration window) {
            this.windowNanos = window.toNanos();
        }

        private Decision consume(long now, int capacity) {
            while (!requests.isEmpty() && now - requests.peekFirst() >= windowNanos) {
                requests.removeFirst();
            }
            if (requests.size() < capacity) {
                requests.addLast(now);
                return new Decision(true, 0);
            }
            return new Decision(false, retryAfterSeconds(windowNanos - (now - requests.peekFirst())));
        }
    }

    public record Decision(boolean allowed, long retryAfterSeconds) {}
}

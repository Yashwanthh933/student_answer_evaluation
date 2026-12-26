package com.answerscripts.auth;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("rate-limit")
public record RateLimitProperties(
        @DefaultValue Login login,
        @DefaultValue Bulk bulk,
        @DefaultValue("1m") Duration cleanupInterval) {

    public RateLimitProperties {
        if (login == null) login = new Login(10, Duration.ofMinutes(15));
        if (bulk == null) bulk = new Bulk(3, Duration.ofMinutes(1));
        if (!positive(cleanupInterval)) {
            throw new IllegalArgumentException("Rate-limit cleanup interval must be positive.");
        }
    }

    public record Login(
            @DefaultValue("10") int maxAttempts,
            @DefaultValue("15m") Duration window) {
        public Login {
            if (maxAttempts < 1 || !positive(window)) {
                throw new IllegalArgumentException("Login rate limits must be positive.");
            }
        }
    }

    public record Bulk(
            @DefaultValue("3") int maxRequests,
            @DefaultValue("1m") Duration window) {
        public Bulk {
            if (maxRequests < 1 || !positive(window)) {
                throw new IllegalArgumentException("Bulk-operation rate limits must be positive.");
            }
        }
    }

    private static boolean positive(Duration duration) {
        return duration != null && !duration.isZero() && !duration.isNegative()
                && duration.compareTo(Duration.ofDays(365)) <= 0;
    }
}

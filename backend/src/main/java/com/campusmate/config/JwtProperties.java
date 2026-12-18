package com.campusmate.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param secret   HS256 signing secret from JWT_SECRET (at least 32 characters); never logged
 * @param ttlHours how long a login stays valid (24 h for the demo)
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, int ttlHours) {

    public JwtProperties {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET must be set and at least 32 characters long (see secrets/README.md)");
        }
        if (ttlHours <= 0) {
            ttlHours = 24;
        }
    }
}

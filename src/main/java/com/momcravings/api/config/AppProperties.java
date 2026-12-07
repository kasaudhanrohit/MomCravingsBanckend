package com.momcravings.api.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(ZoneId zone, Jwt jwt, Cors cors, Bootstrap bootstrap) {

    public record Jwt(String secret, Duration ttl, String issuer) {
        public Jwt {
            if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
                throw new IllegalStateException("JWT_SECRET must be set and at least 32 characters long.");
            }
        }
    }

    public record Cors(List<String> allowedOrigins) {}

    public record Bootstrap(String adminEmail, String adminPassword, String adminName, String adminMobile, boolean demoCustomers) {}
}

package com.momcravings.api.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(ZoneId zone, Jwt jwt, Cors cors, Bootstrap bootstrap, Mail mail) {

    /**
     * Outgoing email (SMTP) for one-time codes. With no host, codes are written to the log only when
     * logCodes is true (local development); otherwise registration answers 503 until email is set up.
     */
    public record Mail(String host, int port, String username, String password, String from, boolean logCodes) {
        public boolean configured() {
            return host != null && !host.isBlank();
        }
    }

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

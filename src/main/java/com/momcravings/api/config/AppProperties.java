package com.momcravings.api.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(ZoneId zone, Jwt jwt, Cors cors, Bootstrap bootstrap, Mail mail) {

    /**
     * Outgoing email for one-time codes. The MomCravings mailer (a small Node.js service that sends through
     * Gmail) is used when relayUrl and relaySecret are set: it is called over HTTPS, which works where SMTP
     * ports are blocked (Render's free tier). Otherwise SMTP when host is set. With neither, codes are
     * written to the log only when logCodes is true (local development); otherwise registration answers 503.
     */
    public record Mail(String host, int port, String username, String password, String from, boolean logCodes,
                       String relayUrl, String relaySecret) {
        public boolean smtp() {
            return set(host);
        }

        /** True when the mailer is configured. Only one of the two values, or an http:// URL to another host, is an error. */
        public boolean relay() {
            if (set(relayUrl) != set(relaySecret)) {
                throw new IllegalStateException("MAIL_RELAY_URL and MAIL_RELAY_SECRET must both be set to send email through the mailer.");
            }
            if (!set(relayUrl)) {
                return false;
            }
            java.net.URI uri = java.net.URI.create(relayUrl.trim());
            boolean local = "localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost());
            if (!"https".equals(uri.getScheme()) && !("http".equals(uri.getScheme()) && local)) {
                throw new IllegalStateException("MAIL_RELAY_URL must start with https:// (plain http only for localhost): " + relayUrl);
            }
            return true;
        }

        private static boolean set(String value) {
            return value != null && !value.isBlank();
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

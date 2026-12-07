package com.momcravings.api.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Accepts the connection string exactly as Neon (or Render) shows it,
 * {@code postgresql://user:password@host/db?sslmode=require&channel_binding=require},
 * and turns it into the JDBC URL, username and password Spring Boot needs.
 * A {@code jdbc:postgresql://...} URL is left untouched.
 */
public class DatabaseUrlPostProcessor implements EnvironmentPostProcessor {

    static final String SOURCE_NAME = "convertedDatabaseUrl";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String url;
        try {
            url = environment.getProperty("spring.datasource.url");
        } catch (IllegalArgumentException unresolved) {
            return; // DB_URL not set: Spring Boot reports it later.
        }
        Map<String, Object> converted = convert(url);
        if (!converted.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource(SOURCE_NAME, converted));
        }
    }

    /** Empty when the URL is missing or already in JDBC form. */
    static Map<String, Object> convert(String url) {
        Map<String, Object> props = new LinkedHashMap<>();
        if (url == null) {
            return props;
        }
        String value = url.trim();
        if (value.startsWith("jdbc:")) {
            return props;
        }
        // Tolerate what gets pasted from Neon's dashboard: surrounding quotes, or the whole
        // "psql 'postgresql://...'" command.
        int start = value.indexOf("postgresql://");
        if (start < 0) {
            start = value.indexOf("postgres://");
        }
        if (start < 0) {
            return props;
        }
        value = value.substring(start).replaceAll("[\\s'\"]+$", "");
        URI uri = URI.create(value);
        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(uri.getHost());
        if (uri.getPort() != -1) {
            jdbc.append(':').append(uri.getPort());
        }
        jdbc.append(uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath());
        // channel_binding is a libpq option the JDBC driver doesn't use; TLS still comes from sslmode.
        String query = uri.getRawQuery() == null ? "" : Arrays.stream(uri.getRawQuery().split("&"))
                .filter(p -> !p.isEmpty() && !p.startsWith("channel_binding="))
                .collect(Collectors.joining("&"));
        if (!query.contains("sslmode=")) {
            query = query.isEmpty() ? "sslmode=require" : query + "&sslmode=require";
        }
        jdbc.append('?').append(query);
        props.put("spring.datasource.url", jdbc.toString());

        String userInfo = uri.getRawUserInfo();
        if (userInfo != null && !userInfo.isEmpty()) {
            int colon = userInfo.indexOf(':');
            props.put("spring.datasource.username", decode(colon < 0 ? userInfo : userInfo.substring(0, colon)));
            if (colon >= 0) {
                props.put("spring.datasource.password", decode(userInfo.substring(colon + 1)));
            }
        }
        return props;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}

package com.momcravings.api.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.commons.logging.Log;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.boot.logging.DeferredLogFactory;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Works out the database connection before Spring Boot creates the DataSource.
 *
 * <ul>
 *   <li>Reads the URL from {@code DB_URL}, or {@code DATABASE_URL} / {@code JDBC_DATABASE_URL}, or
 *       {@code spring.datasource.url} (e.g. application-local.yml).</li>
 *   <li>Accepts Neon's connection string as shown in its dashboard
 *       ({@code postgresql://user:password@host/db?sslmode=require&channel_binding=require}), also when it is
 *       pasted with quotes or as the whole {@code psql '...'} command, and turns it into the JDBC URL, username
 *       and password Spring Boot needs. A {@code jdbc:postgresql://...} URL is used as is.</li>
 *   <li>Logs which database is used (never the password), or what is missing.</li>
 * </ul>
 */
public class DatabaseUrlPostProcessor implements EnvironmentPostProcessor {

    static final String SOURCE_NAME = "resolvedDatabaseUrl";
    static final List<String> URL_VARIABLES = List.of("DB_URL", "DATABASE_URL", "JDBC_DATABASE_URL");

    private final Log log;

    public DatabaseUrlPostProcessor(DeferredLogFactory logFactory) {
        this.log = logFactory.getLog(DatabaseUrlPostProcessor.class);
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String origin = null;
        String raw = null;
        for (String name : URL_VARIABLES) {
            String value = environment.getProperty(name);
            if (value != null && !value.isBlank()) {
                origin = name;
                raw = value;
                break;
            }
        }
        if (raw == null) {
            origin = "spring.datasource.url";
            try {
                raw = environment.getProperty(origin);
            } catch (IllegalArgumentException unresolved) {
                raw = null;
            }
        }
        if (raw == null || raw.isBlank() || raw.contains("${")) {
            log.error("No database URL found. Set the DB_URL environment variable (Render: service > Environment) to the "
                    + "Neon connection string, e.g. postgresql://neondb_owner:<password>@<host>/neondb?sslmode=require");
            return;
        }

        Map<String, Object> props = convert(raw);
        if (props.isEmpty()) {
            String trimmed = raw.trim();
            if (!trimmed.startsWith("jdbc:")) {
                log.error(origin + " is not a PostgreSQL URL (it starts with \"" + preview(trimmed) + "\"). Expected "
                        + "postgresql://user:password@host/db?sslmode=require or jdbc:postgresql://host/db?sslmode=require");
                return;
            }
            props.put("spring.datasource.url", trimmed);
        }
        environment.getPropertySources().addFirst(new MapPropertySource(SOURCE_NAME, props));
        log.info("Database: " + describe((String) props.get("spring.datasource.url")) + " (from " + origin + ")");
    }

    /** Converts a postgres(ql):// connection string; empty for a JDBC URL or anything else. */
    static Map<String, Object> convert(String url) {
        Map<String, Object> props = new LinkedHashMap<>();
        if (url == null) {
            return props;
        }
        String value = url.trim();
        if (value.startsWith("jdbc:")) {
            return props;
        }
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

    /** "jdbc:postgresql://host/db?..." without the query string, which may hold a password. */
    static String describe(String jdbcUrl) {
        int q = jdbcUrl.indexOf('?');
        return q < 0 ? jdbcUrl : jdbcUrl.substring(0, q);
    }

    /** The first few characters only, so a mistyped value with a password in it is not logged. */
    private static String preview(String value) {
        return value.length() <= 12 ? value : value.substring(0, 12) + "...";
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}

package com.dhandhawala.persistence;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * Neon (and most hosted Postgres providers) hand out a URL like
 * postgres://user:password@host:5432/db?sslmode=require, but JDBC needs
 * jdbc:postgresql://host:5432/db plus separate username/password.
 * This converts one form to the other so Krishna can paste the Neon
 * connection string into Render exactly as Neon shows it.
 */
public final class DatabaseUrlParser {

    public record JdbcConfig(String url, String username, String password) {
    }

    private DatabaseUrlParser() {
    }

    public static boolean isConfigured(String databaseUrl) {
        return databaseUrl != null && !databaseUrl.isBlank();
    }

    public static JdbcConfig parse(String databaseUrl, String usernameOverride, String passwordOverride) {
        String trimmed = databaseUrl.trim();
        if (trimmed.startsWith("jdbc:")) {
            return new JdbcConfig(trimmed, blankToNull(usernameOverride), blankToNull(passwordOverride));
        }
        URI uri = URI.create(trimmed);
        String scheme = uri.getScheme();
        if (!"postgres".equals(scheme) && !"postgresql".equals(scheme)) {
            throw new IllegalArgumentException(
                    "DATABASE_URL must start with postgres://, postgresql:// or jdbc:postgresql://");
        }
        String username = blankToNull(usernameOverride);
        String password = blankToNull(passwordOverride);
        String userInfo = uri.getRawUserInfo();
        if (userInfo != null) {
            int colon = userInfo.indexOf(':');
            if (username == null) {
                username = decode(colon >= 0 ? userInfo.substring(0, colon) : userInfo);
            }
            if (password == null && colon >= 0) {
                password = decode(userInfo.substring(colon + 1));
            }
        }
        int port = uri.getPort() >= 0 ? uri.getPort() : 5432;
        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://")
                .append(uri.getHost()).append(':').append(port).append(uri.getPath());
        String query = uri.getRawQuery();
        // Neon requires TLS; default to sslmode=require when the URL does
        // not already say how to connect.
        if (query == null || query.isBlank()) {
            jdbc.append("?sslmode=require");
        } else {
            jdbc.append('?').append(query);
            if (!query.contains("sslmode=")) {
                jdbc.append("&sslmode=require");
            }
        }
        return new JdbcConfig(jdbc.toString(), username, password);
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

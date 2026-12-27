package com.dhandhawala.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DatabaseUrlParserTest {

    @Test
    void convertsNeonPostgresUrlToJdbc() {
        DatabaseUrlParser.JdbcConfig jdbc = DatabaseUrlParser.parse(
                "postgres://shop_owner:s3cret@ep-example.aws.neon.tech/neondb?sslmode=require",
                "", "");
        assertEquals("jdbc:postgresql://ep-example.aws.neon.tech:5432/neondb?sslmode=require",
                jdbc.url());
        assertEquals("shop_owner", jdbc.username());
        assertEquals("s3cret", jdbc.password());
    }

    @Test
    void addsSslModeAndDefaultPortWhenMissing() {
        DatabaseUrlParser.JdbcConfig jdbc = DatabaseUrlParser.parse(
                "postgresql://user:pass@db.example.com:6543/shopdb", null, null);
        assertEquals("jdbc:postgresql://db.example.com:6543/shopdb?sslmode=require", jdbc.url());
    }

    @Test
    void explicitUsernameAndPasswordWinOverUrl() {
        DatabaseUrlParser.JdbcConfig jdbc = DatabaseUrlParser.parse(
                "postgres://urluser:urlpass@host/db", "envuser", "envpass");
        assertEquals("envuser", jdbc.username());
        assertEquals("envpass", jdbc.password());
    }

    @Test
    void jdbcUrlPassesThrough() {
        DatabaseUrlParser.JdbcConfig jdbc = DatabaseUrlParser.parse(
                "jdbc:postgresql://localhost:5432/dukaanos", "dukaanos", "pw");
        assertEquals("jdbc:postgresql://localhost:5432/dukaanos", jdbc.url());
        assertEquals("dukaanos", jdbc.username());
    }

    @Test
    void rejectsUnknownSchemeAndDetectsUnconfigured() {
        assertThrows(IllegalArgumentException.class,
                () -> DatabaseUrlParser.parse("mysql://host/db", "", ""));
        assertFalse(DatabaseUrlParser.isConfigured(""));
        assertFalse(DatabaseUrlParser.isConfigured(null));
        assertTrue(DatabaseUrlParser.isConfigured("postgres://host/db"));
    }
}

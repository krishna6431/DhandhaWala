package com.dhandhawala.persistence;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Database wiring, active only when DATABASE_URL is set.
 *
 * Why manual instead of Spring Boot auto-configuration: the app must keep
 * booting (with in-memory storage) before Krishna adds the Neon secret in
 * Render, and must switch to real persistence the moment he does, with no
 * code change. Boot's DataSource auto-configuration cannot express
 * "optional", so it stays excluded in application.yml and this config
 * builds the same beans conditionally. Services receive repositories via
 * ObjectProvider and fall back to in-memory maps when this config is off.
 */
@Configuration
@ConditionalOnExpression("T(org.springframework.util.StringUtils).hasText('${DATABASE_URL:}')")
@EnableJpaRepositories(
        basePackages = "com.dhandhawala.persistence",
        entityManagerFactoryRef = "entityManagerFactory",
        transactionManagerRef = "transactionManager")
public class DatabaseConfig {

    private static final Logger log =
            LoggerFactory.getLogger(DatabaseConfig.class);

    @Bean
    public DataSource dataSource(
            @Value("${DATABASE_URL}") String databaseUrl,
            @Value("${DATABASE_USERNAME:}") String username,
            @Value("${DATABASE_PASSWORD:}") String password) {
        DatabaseUrlParser.JdbcConfig jdbc = DatabaseUrlParser.parse(databaseUrl, username, password);
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbc.url());
        config.setUsername(jdbc.username());
        config.setPassword(jdbc.password());
        // Render free tier + Neon free tier: keep the pool tiny so idle
        // connections do not exhaust Neon's connection limit.
        config.setMaximumPoolSize(5);
        config.setMinimumIdle(0);
        config.setPoolName("dhandhawala-db");
        return new HikariDataSource(config);
    }

    @Bean
    public LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
        LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(dataSource);
        factory.setPackagesToScan("com.dhandhawala.persistence");
        HibernateJpaVendorAdapter vendorAdapter = new HibernateJpaVendorAdapter();
        vendorAdapter.setGenerateDdl(false);
        factory.setJpaVendorAdapter(vendorAdapter);
        Properties properties = new Properties();
        // update creates missing tables/columns but never drops data.
        // A migration tool (Flyway) replaces this once the schema settles.
        properties.put("hibernate.hbm2ddl.auto", "update");
        properties.put("hibernate.jdbc.time_zone", "UTC");
        factory.setJpaProperties(properties);
        return factory;
    }

    @Bean
    public PlatformTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }

    /**
     * Drops the enum check constraint Hibernate created on
     * idempotency_records.operation when the table first appeared.
     * hbm2ddl update never widens that constraint, so adding a new
     * IdempotencyOperation (CREATE_BILL, RECORD_DUE_PAYMENT) would
     * fail every claim insert against the old allowed-values list.
     * The Java enum plus the varchar length remain the guard; this
     * runs on every startup and is a no-op once the constraint is
     * gone. A migration tool replaces this with the schema work.
     */
    @Bean
    public ApplicationRunner dropIdempotencyOperationCheck(DataSource dataSource) {
        return args -> {
            List<String> constraints = new ArrayList<>();
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement query = connection.prepareStatement(
                         "select conname from pg_constraint "
                                 + "where conrelid = 'idempotency_records'::regclass "
                                 + "and contype = 'c' "
                                 + "and pg_get_constraintdef(oid) like '%operation%'");
                 ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    constraints.add(rows.getString(1));
                }
            } catch (Exception failure) {
                // Table may not exist yet on a brand-new database;
                // hbm2ddl creates it with current enum values.
                log.warn("Idempotency constraint check skipped: {}",
                        failure.getMessage());
                return;
            }
            for (String constraint : constraints) {
                try (Connection connection = dataSource.getConnection();
                     Statement statement = connection.createStatement()) {
                    statement.execute("alter table idempotency_records "
                            + "drop constraint if exists \"" + constraint + "\"");
                    log.info("Dropped stale idempotency operation "
                            + "check constraint {}", constraint);
                }
            }
        };
    }
}

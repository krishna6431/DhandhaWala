package com.dhandhawala.persistence;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import java.util.Properties;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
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
}

package com.dhandhawala.common;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * The frontend runs on Vercel and the API on Render, so every browser call
 * is cross-origin. Without this config the browser blocks shop creation
 * and login before the request ever reaches a controller.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns(
                        "https://dhandhawala.vercel.app",
                        "https://*.vercel.app",
                        "http://localhost:*")
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("Idempotency-Replayed")
                .maxAge(3600);
    }
}

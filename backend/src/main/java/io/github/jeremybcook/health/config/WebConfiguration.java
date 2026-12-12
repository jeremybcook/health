package io.github.jeremybcook.health.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfiguration implements WebMvcConfigurer {
    private final String frontendOrigin;

    public WebConfiguration(
        @Value("${health.frontend.origin:http://localhost:5173}") String frontendOrigin
    ) {
        this.frontendOrigin = frontendOrigin;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/sync")
            .allowedOrigins(frontendOrigin)
            .allowedMethods("GET", "POST")
            .allowedHeaders("X-Sync-Token")
            .maxAge(3600);
        registry.addMapping("/api/**")
            .allowedOrigins(frontendOrigin)
            .allowedMethods("GET")
            .maxAge(3600);
    }
}

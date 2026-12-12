package io.github.jeremybcook.health;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class HealthApplication {
    /** Starts the Spring Boot backend. */
    public static void main(String[] args) {
        SpringApplication.run(HealthApplication.class, args);
    }
}

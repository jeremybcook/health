package io.github.jeremybcook.health.weight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.jeremybcook.health.HealthApplication;

class WeightRepositoryTest {
    @TempDir
    Path directory;

    /** Checks lookups, range boundaries, ordering, and nullable measurements. */
    @Test
    void readsWeightsAndPreservesNullValues() throws IOException {
        Path database = Files.createFile(directory.resolve("weights.db"));

        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(HealthApplication.class)
            .run("--HEALTH_DB_URL=jdbc:sqlite:" + database.toUri() + "?mode=rw",
                "--spring.main.web-application-type=none")) {

            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);

            jdbc.execute("""
                CREATE TABLE weights (
                    sample_pk INTEGER PRIMARY KEY, timestamp_gmt INTEGER NOT NULL,
                    local_timestamp INTEGER, weight_g INTEGER NOT NULL, bmi REAL,
                    body_fat_pct REAL, body_water_pct REAL, bone_mass_g INTEGER,
                    muscle_mass_g INTEGER, physique_rating INTEGER, visceral_fat INTEGER,
                    metabolic_age REAL, weight_delta_g REAL
                )
                """);

            WeightService service = context.getBean(WeightService.class);

            assertThat(service.findLatest()).isEmpty();
            assertThat(service.findBySamplePk(99)).isEmpty();

            jdbc.update("""
                INSERT INTO weights VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, 10L, 1000L, 2000L, 80000L, 25.5, 20.0, 50.0, 3000L, 30000L, 4L, 5L, 42.5, -12.5);

            jdbc.update("INSERT INTO weights (sample_pk, timestamp_gmt, weight_g) VALUES (?, ?, ?)",
                11L, 1000L, 81000L);

            jdbc.update("INSERT INTO weights (sample_pk, timestamp_gmt, weight_g) VALUES (?, ?, ?)",
                12L, 2000L, 82000L);

            assertThat(service.findBySamplePk(10)).contains(new Weight(
                10, 1000, 2000L, 80000, 25.5, 20.0, 50.0, 3000L, 30000L, 4L, 5L, 42.5, -12.5));
            assertThat(service.findBySamplePk(11)).contains(new Weight(
                11, 1000, null, 81000, null, null, null, null, null, null, null, null, null));

            assertThat(service.findLatest()).get().extracting(Weight::samplePk).isEqualTo(12L);
            assertThat(service.findByTimestampRange(1000, 2000))
                .extracting(Weight::samplePk).containsExactly(10L, 11L);
            assertThat(service.findByTimestampRange(2000, 3000))
                .extracting(Weight::samplePk).containsExactly(12L);
            assertThat(service.findByTimestampRange(0, 1000)).isEmpty();

            assertThatThrownBy(() -> service.findByTimestampRange(2000, 2000))
                .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> service.findByTimestampRange(2000, 1000))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }
}

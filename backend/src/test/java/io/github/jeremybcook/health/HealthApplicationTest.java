package io.github.jeremybcook.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

class HealthApplicationTest {
    @TempDir
    Path directory;

    /** Checks startup and connectivity without creating a schema. */
    @Test
    void connectsToExistingSqliteDatabase() throws Exception {
        Path database = Files.createFile(directory.resolve("health test.db"));

        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(HealthApplication.class)
            .run("--HEALTH_DB_URL=jdbc:sqlite:" + database.toUri() + "?mode=rw", "--server.port=0")) {

            assertThat(context.getEnvironment().getProperty("spring.sql.init.mode")).isEqualTo("never");

            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);

            assertThat(jdbc.queryForObject("SELECT 1", Integer.class)).isEqualTo(1);
            assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table'", Integer.class)).isZero();

            MockMvcBuilders.webAppContextSetup((WebApplicationContext) context)
                .build()
                .perform(options("/api/weights")
                    .header("Origin", "http://localhost:5173")
                    .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("GET")));

            MockMvcBuilders.webAppContextSetup((WebApplicationContext) context)
                .build()
                .perform(options("/api/sync")
                    .header("Origin", "http://localhost:5173")
                    .header("Access-Control-Request-Method", "POST")
                    .header("Access-Control-Request-Headers", "X-Sync-Token"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("POST")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("X-Sync-Token")));
        }
    }

    /** Checks that read-write mode does not create a missing database. */
    @Test
    void rejectsMissingDatabaseInReadWriteMode() {
        Path missing = directory.resolve("missing.db");

        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(HealthApplication.class)
            .run("--HEALTH_DB_URL=jdbc:sqlite:" + missing.toUri() + "?mode=rw",
                "--spring.main.web-application-type=none")) {

            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);

            assertThatThrownBy(() -> jdbc.queryForObject("SELECT 1", Integer.class))
                .isInstanceOf(DataAccessException.class);

            assertThat(missing).doesNotExist();
        }
    }
}

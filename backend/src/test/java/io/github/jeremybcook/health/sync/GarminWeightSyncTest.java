package io.github.jeremybcook.health.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import io.github.jeremybcook.client.garmin.model.WeightRangeDTO;
import io.github.jeremybcook.health.HealthApplication;
import io.github.jeremybcook.health.weight.Weight;
import io.github.jeremybcook.health.weight.WeightService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

class GarminWeightSyncTest {
    private static final ZoneId ZONE  = ZoneId.of("America/Los_Angeles");
    private static final Clock  CLOCK = Clock.fixed(Instant.parse("2024-03-10T12:00:00Z"), ZONE);

    @TempDir
    Path directory;

    /*-----------------------------------------------------------------------*/
    // Sync tests
    /*-----------------------------------------------------------------------*/

    /** Checks insert-only behavior, dry-run counts, and repeated syncs. */
    @Test
    void insertsOnlyNewRecordsAndDryRunDoesNotWrite() throws Exception {
        try (ConfigurableApplicationContext context = database()) {
            WeightService service = context.getBean(WeightService.class);
            JdbcTemplate  jdbc    = context.getBean(JdbcTemplate.class);

            jdbc.update("INSERT INTO weights (sample_pk, timestamp_gmt, weight_g) VALUES (?, ?, ?)",
                1L, Instant.parse("2024-02-20T12:00:00Z").toEpochMilli(), 80000L);

            List<String> ranges = new ArrayList<>();

            GarminWeightSync sync = sync(service, (start, end) -> {
                ranges.add(start + "/" + end);
                return start.equals(LocalDate.of(2024, 1, 21))
                    ? response("""
                        {"dailyWeightSummaries":[{"numOfWeightEntries":2,"allWeightMetrics":[
                          {"samplePk":1,"timestampGMT":1708430400000,"weight":90000},
                          {"samplePk":2,"timestampGMT":1709000000000,"date":1708971200000,
                           "weight":81000,"bmi":25.5,"weightDelta":-2.5}
                        ]}]}
                        """)
                    : response("""
                        {"dailyWeightSummaries":[{"numOfWeightEntries":1,"allWeightMetrics":[],
                          "latestWeight":{"samplePk":3,"timestampGMT":1709500000000,"weight":82000}}]}
                        """);
            });

            assertThat(sync.run(true)).isEqualTo(2);
            assertThat(service.findBySamplePk(2)).isEmpty();
            assertThat(context.getBean(SyncMetadataRepository.class).lastSuccess()).isEmpty();
            assertThat(ranges).containsExactly("2024-01-21/2024-02-19", "2024-02-20/2024-03-10");

            ranges.clear();

            assertThat(sync.run(false)).isEqualTo(2);
            assertThat(context.getBean(SyncMetadataRepository.class).lastSuccess()).contains(CLOCK.instant());
            assertThat(service.findBySamplePk(1).orElseThrow().weightGrams()).isEqualTo(80000);
            assertThat(service.findBySamplePk(2)).contains(new Weight(
                2, 1709000000000L, 1708971200000L, 81000, 25.5,
                null, null, null, null, null, null, null, -2.5));
            assertThat(service.findBySamplePk(3).orElseThrow().weightGrams()).isEqualTo(82000);

            assertThat(sync.run(false)).isZero();
            service.insertSynced(List.of(), Clock.offset(CLOCK, java.time.Duration.ofMinutes(1)));
            assertThat(context.getBean(SyncMetadataRepository.class).lastSuccess())
                .contains(CLOCK.instant().plusSeconds(60));
        }
    }

    /** Checks the initial search date and consecutive bounded request windows. */
    @Test
    void searchesFromConfiguredStartInBoundedConsecutiveWindows() throws Exception {
        try (ConfigurableApplicationContext context = database()) {
            List<String> ranges = new ArrayList<>();

            GarminWeightSync sync = sync(context.getBean(WeightService.class), (start, end) -> {
                ranges.add(start + "/" + end);
                return response("{\"dailyWeightSummaries\":[]}");
            });

            assertThat(sync.run(true)).isZero();
            assertThat(ranges).containsExactly(
                "2024-01-01/2024-01-30", "2024-01-31/2024-02-29", "2024-03-01/2024-03-10");
        }
    }

    /** Checks that invalid responses and fetch errors do not write records. */
    @Test
    void rejectsIncompleteOrInvalidDataAndFetchFailureWithoutWriting() throws Exception {
        try (ConfigurableApplicationContext context = database()) {
            WeightService service = context.getBean(WeightService.class);
            context.getBean(SyncMetadataRepository.class).recordSuccess(CLOCK.instant());

            List<String> badResponses = List.of(
                "{}",
                "{\"dailyWeightSummaries\":[{\"numOfWeightEntries\":2,\"allWeightMetrics\":[]}]}",
                "{\"dailyWeightSummaries\":[{\"numOfWeightEntries\":1,\"latestWeight\":{\"weight\":80000}}]}",
                "{\"dailyWeightSummaries\":[{\"numOfWeightEntries\":1,\"latestWeight\":"
                    + "{\"samplePk\":1,\"timestampGMT\":1,\"weight\":80000.5}}]}"
            );

            for (String json : badResponses) {
                GarminWeightSync sync = sync(service, (start, end) -> response(json));

                assertThatThrownBy(() -> sync.run(false)).isInstanceOf(IllegalStateException.class);
            }

            GarminWeightSync failing = sync(service, (start, end) -> {
                if (start.equals(LocalDate.of(2024, 1, 1))) {
                    return response("{\"dailyWeightSummaries\":[{\"numOfWeightEntries\":1,"
                        + "\"latestWeight\":{\"samplePk\":1,\"timestampGMT\":1,\"weight\":80000}}]}");
                }

                throw new IOException("Synthetic API failure");
            });

            assertThatThrownBy(() -> failing.run(false))
                .isInstanceOf(IOException.class).hasMessage("Synthetic API failure");
            assertThat(service.findBySamplePk(1)).isEmpty();
            assertThat(context.getBean(SyncMetadataRepository.class).lastSuccess()).contains(CLOCK.instant());
        }
    }

    /** Checks that a failed insert rolls back earlier inserts in the same batch. */
    @Test
    void rollsBackAllInsertsWhenDatabaseRejectsOne() throws Exception {
        try (ConfigurableApplicationContext context = database()) {
            WeightService service = context.getBean(WeightService.class);
            Weight valid   = new Weight(1, 1, null, 80000, null, null, null, null, null, null, null, null, null);
            Weight invalid = new Weight(2, 2, null, -1, null, null, null, null, null, null, null, null, null);

            assertThatThrownBy(() -> service.insertSynced(List.of(valid, invalid), CLOCK))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
            assertThat(service.findBySamplePk(1)).isEmpty();
            assertThat(context.getBean(SyncMetadataRepository.class).lastSuccess()).isEmpty();
        }
    }

    @Test
    void rollsBackWeightsWhenMetadataWriteFails() throws Exception {
        try (ConfigurableApplicationContext context = database()) {
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            jdbc.execute("DROP TABLE sync_metadata");
            Weight weight = new Weight(1, 1, null, 80000, null, null, null, null, null, null, null, null, null);
            assertThatThrownBy(() -> context.getBean(WeightService.class).insertSynced(List.of(weight), CLOCK))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
            assertThat(context.getBean(WeightService.class).findBySamplePk(1)).isEmpty();
        }
    }

    @Test
    void migrationIsIdempotentAndLockExcludesAnotherSync() throws Exception {
        try (ConfigurableApplicationContext context = database()) {
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            jdbc.execute("DROP TABLE sync_metadata");
            var manager = context.getBean(org.springframework.transaction.PlatformTransactionManager.class);
            SyncSchemaMigrationApplication.apply(jdbc, manager);
            SyncSchemaMigrationApplication.apply(jdbc, manager);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM schema_migrations", Integer.class)).isEqualTo(1);
            SyncLock lock = context.getBean(SyncLock.class);
            lock.run(() -> assertThatThrownBy(() -> lock.run(() -> {}))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("already running"));
        }
    }

    /*-----------------------------------------------------------------------*/
    // Test helpers
    /*-----------------------------------------------------------------------*/

    /** Creates a sync with a fixed clock and synthetic weight source. */
    private GarminWeightSync sync(WeightService service, GarminWeightSync.WeightSource source) {
        return new GarminWeightSync(service, CLOCK, ZONE, LocalDate.of(2024, 1, 1), source);
    }

    /** Parses a synthetic Garmin response for a test. */
    private static WeightRangeDTO response(String json) {
        return new Gson().fromJson(json, WeightRangeDTO.class);
    }

    /** Creates an isolated SQLite database and Spring context for a test. */
    private ConfigurableApplicationContext database() throws IOException {
        Path database = Files.createTempFile(directory, "weights", ".db");

        ConfigurableApplicationContext context = new SpringApplicationBuilder(HealthApplication.class)
            .run("--HEALTH_DB_URL=jdbc:sqlite:" + database.toUri() + "?mode=rw",
                "--spring.main.web-application-type=none");

        context.getBean(JdbcTemplate.class).execute("""
            CREATE TABLE weights (
                sample_pk INTEGER PRIMARY KEY, timestamp_gmt INTEGER NOT NULL,
                local_timestamp INTEGER, weight_g INTEGER NOT NULL CHECK (weight_g > 0),
                bmi REAL, body_fat_pct REAL, body_water_pct REAL, bone_mass_g INTEGER,
                muscle_mass_g INTEGER, physique_rating INTEGER, visceral_fat INTEGER,
                metabolic_age REAL, weight_delta_g REAL
            )
            """);

        context.getBean(JdbcTemplate.class).execute(
            "CREATE TABLE sync_metadata (name TEXT PRIMARY KEY NOT NULL, completed_at TEXT NOT NULL)");

        return context;
    }
}

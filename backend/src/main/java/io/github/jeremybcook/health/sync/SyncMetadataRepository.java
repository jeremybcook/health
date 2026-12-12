package io.github.jeremybcook.health.sync;

import java.time.Instant;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SyncMetadataRepository {
    private final JdbcClient jdbc;

    public SyncMetadataRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Instant> lastSuccess() {
        return jdbc.sql("SELECT completed_at FROM sync_metadata WHERE name = 'garmin_weight'")
            .query(String.class)
            .optional()
            .map(Instant::parse);
    }

    public void recordSuccess(Instant completedAt) {
        jdbc.sql("""
            INSERT INTO sync_metadata (name, completed_at) VALUES ('garmin_weight', :completedAt)
            ON CONFLICT(name) DO UPDATE SET completed_at = excluded.completed_at
            """)
            .param("completedAt", completedAt.toString())
            .update();
    }
}

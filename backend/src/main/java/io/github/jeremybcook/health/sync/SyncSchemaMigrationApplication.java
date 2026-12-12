package io.github.jeremybcook.health.sync;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.jeremybcook.health.HealthApplication;

public class SyncSchemaMigrationApplication {
    /** Applies the explicit, versioned sync metadata migration. */
    public static void main(String[] args) throws Exception {
        if (args.length != 0) throw new IllegalArgumentException("Migration takes no arguments.");

        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(HealthApplication.class)
                .web(WebApplicationType.NONE).run()) {
            context.getBean(SyncLock.class).run(() -> {
                JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
                apply(jdbc, context.getBean(PlatformTransactionManager.class));
                System.out.println("Sync metadata migration is applied.");
            });
        }
    }

    static void apply(JdbcTemplate jdbc, PlatformTransactionManager manager) {
        new TransactionTemplate(manager).executeWithoutResult(status -> {
            Integer weights = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = 'weights'", Integer.class);
            if (weights == null || weights != 1) throw new IllegalStateException("Existing weights table not found.");
            jdbc.execute("CREATE TABLE IF NOT EXISTS schema_migrations (version TEXT PRIMARY KEY NOT NULL)");
            Integer applied = jdbc.queryForObject(
                "SELECT COUNT(*) FROM schema_migrations WHERE version = '001_sync_metadata'", Integer.class);
            if (applied != null && applied == 0) {
                jdbc.execute("CREATE TABLE sync_metadata (name TEXT PRIMARY KEY NOT NULL, completed_at TEXT NOT NULL)");
                jdbc.update("INSERT INTO schema_migrations (version) VALUES (?)", "001_sync_metadata");
            }
        });
    }
}

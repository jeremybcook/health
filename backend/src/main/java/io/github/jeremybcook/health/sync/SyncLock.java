package io.github.jeremybcook.health.sync;

import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class SyncLock {
    private final JdbcTemplate jdbc;

    public SyncLock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Prevents simultaneous CLI and web syncs for the same database. */
    public void run(CheckedAction action) throws Exception {
        String database = jdbc.query("PRAGMA database_list", rs -> {
            while (rs.next()) {
                if ("main".equals(rs.getString("name"))) return rs.getString("file");
            }
            throw new IllegalStateException("SQLite main database not found.");
        });
        if (database == null || database.isBlank()) {
            throw new IllegalStateException("Sync requires a file-backed SQLite database.");
        }

        Path dbPath = Path.of(database).toRealPath();
        Path lockPath = dbPath.resolveSibling(dbPath.getFileName() + ".sync.lock");
        try (FileChannel channel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            FileLock lock;
            try {
                lock = channel.tryLock();
            } catch (OverlappingFileLockException e) {
                throw new IllegalStateException("A sync is already running for this database.", e);
            }
            if (lock == null) throw new IllegalStateException("A sync is already running for this database.");
            try (lock) {
                action.run();
            }
        }
    }

    @FunctionalInterface
    public interface CheckedAction {
        void run() throws Exception;
    }
}

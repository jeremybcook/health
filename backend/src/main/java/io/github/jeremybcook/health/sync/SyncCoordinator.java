package io.github.jeremybcook.health.sync;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import jakarta.annotation.PreDestroy;
import io.github.jeremybcook.health.weight.WeightService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class SyncCoordinator {
    private static final Logger LOG = LoggerFactory.getLogger(SyncCoordinator.class);
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final WeightService weights;
    private final SyncLock lock;
    private final SyncMetadataRepository metadata;
    private final String apiKey;
    private final String zone;
    private final String firstDate;
    private final boolean enabled;
    private volatile State state = new State(false, null, null);

    public record State(boolean running, Integer inserted, String error) {}

    public SyncCoordinator(
        WeightService weights, SyncLock lock, SyncMetadataRepository metadata,
        @Value("${GARMIN_PERSONAL_API_KEY:}") String apiKey,
        @Value("${health.garmin.zone:America/Los_Angeles}") String zone,
        @Value("${health.garmin.first-date:2020-01-01}") String firstDate,
        @Value("${health.sync.enabled:false}") boolean enabled
    ) {
        this.weights = weights;
        this.lock = lock;
        this.metadata = metadata;
        this.apiKey = apiKey;
        this.zone = zone;
        this.firstDate = firstDate;
        this.enabled = enabled;
    }

    public boolean enabled() {
        return enabled;
    }

    public State state() {
        return state;
    }

    public synchronized boolean start() {
        if (state.running()) return false;
        state = new State(true, null, null);
        try {
            executor.submit(this::run);
        } catch (RuntimeException e) {
            state = new State(false, null, "Could not start sync.");
            throw e;
        }
        return true;
    }

    private void run() {
        try {
            if (apiKey.isBlank()) throw new IllegalStateException("GARMIN_PERSONAL_API_KEY is not set.");
            int[] inserted = new int[1];
            lock.run(() -> {
                metadata.lastSuccess();
                GarminWeightSync sync = GarminWeightSync.connect(
                    weights, ZoneId.of(zone), LocalDate.parse(firstDate), apiKey);
                inserted[0] = sync.run(false);
            });
            state = new State(false, inserted[0], null);
        } catch (Exception e) {
            LOG.error("Garmin sync failed ({}).", e.getClass().getSimpleName());
            String message = e instanceof IllegalStateException
                && ("GARMIN_PERSONAL_API_KEY is not set.".equals(e.getMessage())
                    || "A sync is already running for this database.".equals(e.getMessage()))
                ? e.getMessage()
                : e instanceof DataAccessException
                ? "Database access failed. Check the migration and read-write connection."
                : "Sync failed. Check backend configuration and logs.";
            state = new State(false, null, message);
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();
    }
}

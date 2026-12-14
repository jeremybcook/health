package io.github.jeremybcook.health.weight;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.time.Clock;

import io.github.jeremybcook.health.sync.SyncMetadataRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WeightService {
    private final WeightRepository weights;
    private final SyncMetadataRepository syncMetadata;

    public WeightService(WeightRepository weights, SyncMetadataRepository syncMetadata) {
        this.weights      = weights;
        this.syncMetadata = syncMetadata;
    }

    /*-----------------------------------------------------------------------*/
    // Reads
    /*-----------------------------------------------------------------------*/

    /** Returns the measurement with this Garmin sample ID, if present. */
    public Optional<Weight> findBySamplePk(long samplePk) {
        return weights.findBySamplePk(samplePk);
    }

    /** Returns the most recent measurement, if one exists. */
    public Optional<Weight> findLatest() {
        return weights.findLatest();
    }

    /** Returns measurements within a UTC epoch-millisecond range: start inclusive, end exclusive. */
    public List<Weight> findByTimestampRange(long startInclusive, long endExclusive) {
        return weights.findByTimestampRange(startInclusive, endExclusive);
    }

    /*-----------------------------------------------------------------------*/
    // Writes
    /*-----------------------------------------------------------------------*/

    /** Inserts unseen sample IDs, or previews the count without writing when dryRun is true. */
    @Transactional
    public int insertNew(List<Weight> records, boolean dryRun) {
        int       inserted = 0;
        Set<Long> seen     = new HashSet<>();

        for (Weight weight : records) {
            if (dryRun) {
                if (seen.add(weight.samplePk()) && weights.findBySamplePk(weight.samplePk()).isEmpty()) {
                    inserted++;
                }
            } else if (weights.insertIfAbsent(weight)) {
                inserted++;
            }
        }

        return inserted;
    }

    /** Commits new measurements and the successful sync time together. */
    @Transactional
    public int insertSynced(List<Weight> records, Clock clock) {
        int inserted = insertNew(records, false);
        syncMetadata.recordSuccess(clock.instant());
        return inserted;
    }
}

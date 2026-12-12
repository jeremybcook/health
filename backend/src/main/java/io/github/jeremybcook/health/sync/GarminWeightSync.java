package io.github.jeremybcook.health.sync;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import io.github.jeremybcook.client.garmin.Garmin;
import io.github.jeremybcook.client.garmin.model.DailyWeightSummary;
import io.github.jeremybcook.client.garmin.model.DateWeightDTO;
import io.github.jeremybcook.client.garmin.model.WeightRangeDTO;
import io.github.jeremybcook.client.garmin.personalapitokenservice.AccessToken;
import io.github.jeremybcook.client.garmin.weightservice.WeightRange;
import io.github.jeremybcook.health.weight.Weight;
import io.github.jeremybcook.health.weight.WeightService;

public class GarminWeightSync {
    private final WeightService weights;
    private final Clock         clock;
    private final ZoneId        zone;
    private final LocalDate     firstDate;
    private final WeightSource  source;

    /*-----------------------------------------------------------------------*/
    // Weight source
    /*-----------------------------------------------------------------------*/

    @FunctionalInterface
    interface WeightSource {
        /** Fetches weight summaries for an inclusive date range. */
        WeightRangeDTO fetch(LocalDate start, LocalDate end) throws Exception;
    }

    GarminWeightSync(WeightService weights, Clock clock, ZoneId zone, LocalDate firstDate, WeightSource source) {
        this.weights   = weights;
        this.clock     = clock;
        this.zone      = zone;
        this.firstDate = firstDate;
        this.source    = source;
    }

    /*-----------------------------------------------------------------------*/
    // Connection and sync
    /*-----------------------------------------------------------------------*/

    /** Authenticates with Garmin and creates a sync using its weight-range endpoint. */
    static GarminWeightSync connect(
        WeightService weights,
        ZoneId        zone,
        LocalDate     firstDate,
        String        apiKey) throws Exception {

        Garmin garmin = new Garmin.Builder().build();
        String token  = new AccessToken.Post().connection(garmin).apikey(apiKey).post();

        garmin.setToken(token);

        return new GarminWeightSync(
            weights,
            Clock.systemUTC(),
            zone,
            firstDate,
            (start, end) -> new WeightRange.Get()
                .connection(garmin)
                .startDate(start.toString())
                .endDate(end.toString())
                .includeAll(true)
                .get());
    }

    /** Fetches and validates the sync range, then imports or previews new records. */
    int run(boolean dryRun) throws Exception {
        LocalDate today = LocalDate.now(clock.withZone(zone));
        LocalDate start = weights.findLatest()
            .map(weight -> Instant.ofEpochMilli(weight.timestampGmt()).atZone(zone).toLocalDate().minusDays(30))
            .orElse(firstDate);

        if (start.isAfter(today)) {
            throw new IllegalStateException("Sync start date is after today.");
        }

        List<Weight> records = new ArrayList<>();

        while (!start.isAfter(today)) {
            LocalDate end = start.plusDays(29);

            if (end.isAfter(today)) {
                end = today;
            }

            addRecords(records, source.fetch(start, end));
            start = end.plusDays(1);
        }

        return dryRun ? weights.insertNew(records, true) : weights.insertSynced(records, clock);
    }

    /*-----------------------------------------------------------------------*/
    // Response validation and mapping
    /*-----------------------------------------------------------------------*/

    /** Validates daily summaries and adds all reported measurements to the record list. */
    private static void addRecords(List<Weight> records, WeightRangeDTO response) {
        if (response == null || response.getDailyWeightSummaries() == null) {
            throw new IllegalStateException("Garmin response is missing daily weight summaries.");
        }

        for (DailyWeightSummary day : response.getDailyWeightSummaries()) {
            if (day == null || day.getNumOfWeightEntries() == null || day.getNumOfWeightEntries() < 0) {
                throw new IllegalStateException("Garmin response has an invalid daily entry count.");
            }

            int                 count   = day.getNumOfWeightEntries();
            List<DateWeightDTO> entries = day.getAllWeightMetrics();

            if (count == 0 && entries == null) {
                entries = List.of();
            }

            if (count == 1 && (entries == null || entries.isEmpty()) && day.getLatestWeight() != null) {
                entries = List.of(day.getLatestWeight());
            }

            if (entries == null || entries.size() != count) {
                throw new IllegalStateException("Garmin response does not contain all daily weight entries.");
            }

            for (DateWeightDTO entry : entries) {
                records.add(toWeight(entry));
            }
        }
    }

    /** Validates a Garmin measurement and converts it to the database model. */
    private static Weight toWeight(DateWeightDTO entry) {
        if (entry == null || entry.getSamplePk() == null || entry.getTimestampGMT() == null) {
            throw new IllegalStateException("Garmin weight is missing samplePk or timestampGMT.");
        }
        
        Long grams = integer(entry.getWeight(), "weight");

        if (grams == null || grams <= 0) {
            throw new IllegalStateException("Garmin weight must be a positive whole number of grams.");
        }

        return new Weight(
            entry.getSamplePk(),
            entry.getTimestampGMT(),
            integer(entry.getDate(), "date"),
            grams,
            finite(entry.getBmi(), "bmi"),
            finite(entry.getBodyFat(), "bodyFat"),
            finite(entry.getBodyWater(), "bodyWater"),
            asLong(entry.getBoneMass()),
            asLong(entry.getMuscleMass()),
            asLong(entry.getPhysiqueRating()),
            asLong(entry.getVisceralFat()),
            finite(entry.getMetabolicAge(), "metabolicAge"),
            finite(entry.getWeightDelta(), "weightDelta")
        );
    }

    /** Converts an optional number to a 64-bit integer without losing precision. */
    private static Long integer(Double value, String field) {
        if (value == null) {
            return null;
        }

        if (!Double.isFinite(value)) {
            throw new IllegalStateException("Garmin " + field + " must be a finite integer.");
        }

        try {
            return BigDecimal.valueOf(value).longValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalStateException("Garmin " + field + " must be a 64-bit integer.", e);
        }
    }

    /** Rejects non-finite optional decimal values. */
    private static Double finite(Double value, String field) {
        if (value != null && !Double.isFinite(value)) {
            throw new IllegalStateException("Garmin " + field + " must be finite.");
        }

        return value;
    }

    /** Converts an optional integer to a long while preserving null. */
    private static Long asLong(Integer value) {
        return value == null ? null : value.longValue();
    }
}

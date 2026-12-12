package io.github.jeremybcook.health.weight;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class WeightRepository {
    private static final String COLUMNS = """
        sample_pk, timestamp_gmt, local_timestamp, weight_g, bmi, body_fat_pct,
        body_water_pct, bone_mass_g, muscle_mass_g, physique_rating, visceral_fat,
        metabolic_age, weight_delta_g
        """;

    private static final RowMapper<Weight> MAPPER = (rs, rowNum) -> new Weight(
        rs.getLong    ("sample_pk"          ),
        rs.getLong    ("timestamp_gmt"      ),
        nullableLong  (rs, "local_timestamp"),
        rs.getLong    ("weight_g"           ),
        nullableDouble(rs, "bmi"            ),
        nullableDouble(rs, "body_fat_pct"   ),
        nullableDouble(rs, "body_water_pct" ),
        nullableLong  (rs, "bone_mass_g"    ),
        nullableLong  (rs, "muscle_mass_g"  ),
        nullableLong  (rs, "physique_rating"),
        nullableLong  (rs, "visceral_fat"   ),
        nullableDouble(rs, "metabolic_age"  ),
        nullableDouble(rs, "weight_delta_g" )
    );

    private final JdbcClient jdbc;

    public WeightRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /*-----------------------------------------------------------------------*/
    // Reads
    /*-----------------------------------------------------------------------*/

    /** Looks up a measurement by Garmin sample ID. */
    public Optional<Weight> findBySamplePk(long samplePk) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM weights WHERE sample_pk = :samplePk")
            .param("samplePk", samplePk)
            .query(MAPPER)
            .optional();
    }

    /** Returns the latest measurement, using sample ID to break timestamp ties. */
    public Optional<Weight> findLatest() {
        return jdbc.sql("SELECT " + COLUMNS
                + " FROM weights ORDER BY timestamp_gmt DESC, sample_pk DESC LIMIT 1")
            .query(MAPPER)
            .optional();
    }

    /** Returns measurements in an inclusive-start, exclusive-end UTC millisecond range. */
    public List<Weight> findByTimestampRange(long startInclusive, long endExclusive) {
        if (startInclusive >= endExclusive) {
            throw new IllegalArgumentException("Start timestamp must be before end timestamp.");
        }

        return jdbc.sql("SELECT " + COLUMNS
                + " FROM weights WHERE timestamp_gmt >= :start AND timestamp_gmt < :end"
                + " ORDER BY timestamp_gmt, sample_pk")
            .param("start", startInclusive)
            .param("end", endExclusive)
            .query(MAPPER)
            .list();
    }

    /*-----------------------------------------------------------------------*/
    // Writes
    /*-----------------------------------------------------------------------*/

    /** Inserts a measurement only if its sample ID is new; returns whether it was inserted. */
    public boolean insertIfAbsent(Weight weight) {
        return jdbc.sql("""
                INSERT INTO weights (
                    sample_pk, timestamp_gmt, local_timestamp, weight_g, bmi, body_fat_pct,
                    body_water_pct, bone_mass_g, muscle_mass_g, physique_rating, visceral_fat,
                    metabolic_age, weight_delta_g
                ) VALUES (
                    :samplePk, :timestampGmt, :localTimestamp, :weightGrams, :bmi, :bodyFat,
                    :bodyWater, :boneMass, :muscleMass, :physiqueRating, :visceralFat,
                    :metabolicAge, :weightDelta
                ) ON CONFLICT(sample_pk) DO NOTHING
                """)
            .param("samplePk",       weight.samplePk())
            .param("timestampGmt",   weight.timestampGmt())
            .param("localTimestamp", weight.localTimestamp())
            .param("weightGrams",    weight.weightGrams())
            .param("bmi",            weight.bmi())
            .param("bodyFat",        weight.bodyFatPercent())
            .param("bodyWater",      weight.bodyWaterPercent())
            .param("boneMass",       weight.boneMassGrams())
            .param("muscleMass",     weight.muscleMassGrams())
            .param("physiqueRating", weight.physiqueRating())
            .param("visceralFat",    weight.visceralFat())
            .param("metabolicAge",   weight.metabolicAge())
            .param("weightDelta",    weight.weightDeltaGrams())
            .update() == 1;
    }

    /*-----------------------------------------------------------------------*/
    // Column mapping
    /*-----------------------------------------------------------------------*/

    /** Reads an integer column while preserving SQL nulls. */
    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);

        return rs.wasNull() ? null : value;
    }

    /** Reads a decimal column while preserving SQL nulls. */
    private static Double nullableDouble(ResultSet rs, String column) throws SQLException {
        double value = rs.getDouble(column);

        return rs.wasNull() ? null : value;
    }
}

package io.github.jeremybcook.health.weight;

/** Represents one stored weight measurement and its optional body composition values. */
public record Weight(
    long   samplePk,
    long   timestampGmt,
    Long   localTimestamp,
    long   weightGrams,
    Double bmi,
    Double bodyFatPercent,
    Double bodyWaterPercent,
    Long   boneMassGrams,
    Long   muscleMassGrams,
    Long   physiqueRating,
    Long   visceralFat,
    Double metabolicAge,
    Double weightDeltaGrams
) {
}

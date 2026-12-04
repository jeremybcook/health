export interface Weight {
  samplePk: number
  timestampGmt: number
  localTimestamp: number | null
  weightGrams: number
  bmi: number | null
  bodyFatPercent: number | null
  bodyWaterPercent: number | null
  boneMassGrams: number | null
  muscleMassGrams: number | null
  physiqueRating: number | null
  visceralFat: number | null
  metabolicAge: number | null
  weightDeltaGrams: number | null
}

import type { Weight } from '../types/weight'

export const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL ?? 'http://127.0.0.1:8080'
).replace(/\/$/, '')

interface DateRange {
  from: string
  through: string
}

function localDateStart(date: string): Date {
  const [year, month, day] = date.split('-').map(Number)
  return new Date(year, month - 1, day)
}

function getRangeInstants({ from, through }: DateRange): {
  from: string
  to: string
} {
  const start = localDateStart(from)
  const end = localDateStart(through)

  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) {
    throw new Error('Choose a valid date range.')
  }

  end.setDate(end.getDate() + 1)

  if (start >= end) {
    throw new Error('The start date must be on or before the end date.')
  }

  return { from: start.toISOString(), to: end.toISOString() }
}

async function request(path: string, signal?: AbortSignal): Promise<Response> {
  let response: Response

  try {
    response = await fetch(`${API_BASE_URL}${path}`, { signal })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') {
      throw error
    }
    throw new Error('Could not reach the health API. Is the backend running?')
  }

  return response
}

function isWeight(value: unknown): value is Weight {
  if (typeof value !== 'object' || value === null) {
    return false
  }

  const weight = value as Record<string, unknown>
  const requiredNumbers = ['samplePk', 'timestampGmt', 'weightGrams']
  const optionalNumbers = [
    'localTimestamp',
    'bmi',
    'bodyFatPercent',
    'bodyWaterPercent',
    'boneMassGrams',
    'muscleMassGrams',
    'physiqueRating',
    'visceralFat',
    'metabolicAge',
    'weightDeltaGrams',
  ]

  return (
    requiredNumbers.every(
      (field) => typeof weight[field] === 'number' && Number.isFinite(weight[field]),
    ) &&
    optionalNumbers.every(
      (field) =>
        weight[field] === null ||
        (typeof weight[field] === 'number' && Number.isFinite(weight[field])),
    )
  )
}

async function readWeight(response: Response): Promise<Weight> {
  const value: unknown = await response.json()

  if (!isWeight(value)) {
    throw new Error('The health API returned an invalid weight record.')
  }

  return value
}

export async function fetchLatestWeight(
  signal?: AbortSignal,
): Promise<Weight | null> {
  const response = await request('/api/weights/latest', signal)

  if (response.status === 404) {
    return null
  }

  if (!response.ok) {
    throw new Error(`Latest weight request failed (${response.status}).`)
  }

  return readWeight(response)
}

export async function fetchWeights(
  range: DateRange,
  signal?: AbortSignal,
): Promise<Weight[]> {
  const instants = getRangeInstants(range)
  const query = new URLSearchParams(instants)
  const response = await request(`/api/weights?${query}`, signal)

  if (!response.ok) {
    throw new Error(`Weight history request failed (${response.status}).`)
  }

  const value: unknown = await response.json()

  if (!Array.isArray(value) || !value.every(isWeight)) {
    throw new Error('The health API returned an invalid weight history.')
  }

  return value
}

export type { DateRange }

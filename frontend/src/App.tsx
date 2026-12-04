import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { fetchLatestWeight, fetchWeights, type DateRange } from './api/weights'
import { fetchSyncStatus, startSync, type SyncStatus } from './api/sync'
import type { Weight } from './types/weight'
import './App.css'

type WeightUnit = 'lbs' | 'kg'
type SortField = 'timestampGmt' | 'weightGrams' | 'bmi' | 'bodyFatPercent' | 'bodyWaterPercent'
type SortDirection = 'ascending' | 'descending'
type ChartField = Exclude<SortField, 'timestampGmt'>

const WEIGHT_UNIT_KEY = 'health.weightUnit'

const HISTORY_COLUMNS: { field: SortField; label: string }[] = [
  { field: 'timestampGmt',      label: 'Date and time' },
  { field: 'weightGrams',       label: 'Weight'        },
  { field: 'bmi',               label: 'BMI'           },
  { field: 'bodyFatPercent',    label: 'Body fat'      },
  { field: 'bodyWaterPercent',  label: 'Body water'    },
]

const CHART_COLUMNS = HISTORY_COLUMNS.filter(
  (column): column is { field: ChartField; label: string } => column.field !== 'timestampGmt',
)

function getSavedWeightUnit(): { unit: WeightUnit; storageError: string | null } {
  try {
    const saved = localStorage.getItem(WEIGHT_UNIT_KEY)

    return { unit: saved === 'kg' ? 'kg' : 'lbs', storageError: null }
  } catch {
    return {
      unit: 'lbs',
      storageError: 'Your browser could not load the saved weight unit preference.',
    }
  }
}

function toDateInputValue(date: Date): string {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function getDefaultRange(): DateRange {
  const through = new Date()
  const from = new Date(through)
  from.setDate(from.getDate() - 30)

  return {
    from: toDateInputValue(from),
    through: toDateInputValue(through),
  }
}

function convertWeight(weightGrams: number, unit: WeightUnit): number {
  return unit === 'kg' ? weightGrams / 1000 : weightGrams / 453.59237
}

function formatWeight(weightGrams: number, unit: WeightUnit): string {
  return new Intl.NumberFormat(undefined, {
    minimumFractionDigits: 1,
    maximumFractionDigits: 1,
  }).format(convertWeight(weightGrams, unit))
}

function formatDateTime(timestamp: number): string {
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(timestamp)
}

function formatOptional(value: number | null, digits = 1): string {
  if (value === null) {
    return '-'
  }

  return new Intl.NumberFormat(undefined, {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  }).format(value)
}

function App() {
  const defaultRange                        = getDefaultRange()
  const [savedUnit]                         = useState(getSavedWeightUnit)
  const [weightUnit    , setWeightUnit    ] = useState<WeightUnit>(savedUnit.unit)
  const [storageError  , setStorageError  ] = useState<string | null>(savedUnit.storageError)
  const [fromDate      , setFromDate      ] = useState(defaultRange.from)
  const [throughDate   , setThroughDate   ] = useState(defaultRange.through)
  const [requestedRange, setRequestedRange] = useState(defaultRange)
  const [latest        , setLatest        ] = useState<Weight | null>(null)
  const [history       , setHistory       ] = useState<Weight[]>([])
  const [isLoading     , setIsLoading     ] = useState(true)
  const [error         , setError         ] = useState<string | null>(null)
  const [chartField    , setChartField    ] = useState<ChartField>('weightGrams')
  const [sort          , setSort          ] = useState<{ field: SortField; direction: SortDirection }>({
    field: 'timestampGmt',
    direction: 'ascending',
  })

  const sortedHistory = [...history].sort((a, b) => {
    const left = a[sort.field]
    const right = b[sort.field]

    if (left === null) return right === null ? 0 : 1
    if (right === null) return -1

    return sort.direction === 'ascending' ? left - right : right - left
  })

  const refreshHistory = useCallback(() => {
    setIsLoading(true)
    setError(null)
    setRequestedRange((range) => ({ ...range }))
  }, [])

  useEffect(() => {
    const controller = new AbortController()

    Promise.all([
      fetchLatestWeight(controller.signal),
      fetchWeights(requestedRange, controller.signal),
    ])
      .then(([latestWeight, weights]) => {
        setLatest(latestWeight)
        setHistory(weights)
      })
      .catch((cause: unknown) => {
        if (cause instanceof DOMException && cause.name === 'AbortError') {
          return
        }

        setError(
          cause instanceof Error ? cause.message : 'Could not load weight data.',
        )
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setIsLoading(false)
        }
      })

    return () => controller.abort()
  }, [requestedRange])

  function changeSort(field: SortField) {
    setSort((current) => ({
      field,
      direction: current.field === field && current.direction === 'ascending'
        ? 'descending'
        : 'ascending',
    }))
  }

  function changeWeightUnit(unit: WeightUnit) {
    setWeightUnit(unit)

    try {
      localStorage.setItem(WEIGHT_UNIT_KEY, unit)
      setStorageError(null)
    } catch {
      setStorageError('Your browser could not save the weight unit preference.')
    }
  }

  function applyDateRange(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    if (!fromDate || !throughDate || fromDate > throughDate) {
      setError('Choose a start date on or before the end date.')
      return
    }

    setIsLoading(true)
    setError(null)
    setHistory([])
    setRequestedRange({ from: fromDate, through: throughDate })
  }

  return (
    <div className="app-shell">
      <header className="topbar">
        <a className="brand" href="/" aria-label="Health home">
          <span className="brand-mark" aria-hidden="true">
            H
          </span>
          <span>health</span>
        </a>
        <span className="topbar-note">PERSONAL HEALTH DASHBOARD</span>
      </header>

      <main className="content">
        <section className="page-heading">
          <div>
            <p className="eyebrow">OVERVIEW</p>
            <h1>Your weight, at a glance.</h1>
            <p className="intro-copy">
              A clear view of your measurements, stored privately on this device.
            </p>
          </div>
          <div className="heading-controls">
            <label className="unit-selector">
              <span>Weight unit</span>
              <select
                value={weightUnit}
                onChange={(event) => changeWeightUnit(event.target.value === 'kg' ? 'kg' : 'lbs')}
              >
                <option value="lbs">lbs</option>
                <option value="kg">kg</option>
              </select>
            </label>
            <div className="connection-status">
              <span className="status-dot" aria-hidden="true" />
              <span>Local health API</span>
            </div>
          </div>
        </section>

        <SyncPanel onComplete={refreshHistory} />

        {storageError && (
          <div className="alert" role="alert">
            <span>{storageError} Your selection may not persist after a refresh.</span>
          </div>
        )}

        {error && (
          <div className="alert" role="alert">
            <strong>Couldn't load your measurements.</strong>
            <span>{error}</span>
          </div>
        )}

        <section className="card latest-card" aria-label="Latest measurement">
          <div className="card-heading">
            <span className="card-label">LATEST MEASUREMENT</span>
            <span className="weight-icon" aria-hidden="true">
              W
            </span>
          </div>
          {isLoading ? (
            <p className="loading-value">Loading...</p>
          ) : latest ? (
            <>
              <div className="measurement-grid">
                <Metric label="Weight" value={`${formatWeight(latest.weightGrams, weightUnit)} ${weightUnit}`} />
                <Metric label="BMI" value={formatOptional(latest.bmi)} />
                <Metric
                  label="Body fat"
                  value={`${formatOptional(latest.bodyFatPercent)}%`}
                />
                <Metric
                  label="Body water"
                  value={`${formatOptional(latest.bodyWaterPercent)}%`}
                />
              </div>
              <p className="muted measurement-time">
                Recorded {formatDateTime(latest.timestampGmt)}
              </p>
            </>
          ) : (
            <div className="empty-measurement">
              <p className="placeholder-value">No data</p>
              <p className="muted">No measurements have been saved yet.</p>
            </div>
          )}
        </section>

        <HistoryChart
          history={history}
          field={chartField}
          onFieldChange={setChartField}
          weightUnit={weightUnit}
          isLoading={isLoading}
          hasError={Boolean(error)}
        />

        <section className="card history-card">
          <div className="history-heading">
            <div>
              <p className="card-label">YOUR RECORDS</p>
              <h2>Weight history</h2>
            </div>
            <p className="record-count">
              {isLoading
                ? 'Loading...'
                : `${history.length} ${history.length === 1 ? 'record' : 'records'}`}
            </p>
          </div>

          <form className="range-form" onSubmit={applyDateRange}>
            <label>
              <span>From</span>
              <input
                type="date"
                required
                disabled={isLoading}
                value={fromDate}
                onChange={(event) => setFromDate(event.target.value)}
              />
            </label>
            <label>
              <span>Through</span>
              <input
                type="date"
                required
                disabled={isLoading}
                value={throughDate}
                onChange={(event) => setThroughDate(event.target.value)}
              />
            </label>
            <button type="submit" disabled={isLoading}>
              {isLoading ? 'Loading...' : 'Apply range'}
            </button>
          </form>

          {isLoading ? (
            <div className="empty-state" role="status">
              Loading weight history...
            </div>
          ) : history.length === 0 ? (
            <div className="empty-state">
              <span className="empty-state-mark" aria-hidden="true">
                -
              </span>
              <strong>No measurements in this date range</strong>
              <span>Try a wider range or sync more data from Garmin.</span>
            </div>
          ) : (
            <div className="table-scroll">
              <table>
                <thead>
                  <tr>
                    {HISTORY_COLUMNS.map(({ field, label }) => {
                      const active = sort.field === field
                      const nextDirection = active && sort.direction === 'ascending'
                        ? 'descending'
                        : 'ascending'

                      return (
                        <th key={field} scope="col" aria-sort={active ? sort.direction : undefined}>
                          <button
                            type="button"
                            className="sort-button"
                            aria-label={`Sort by ${label} ${nextDirection}`}
                            onClick={() => changeSort(field)}
                          >
                            {label}
                            <span aria-hidden="true">
                              {active ? (sort.direction === 'ascending' ? '▲' : '▼') : '↕'}
                            </span>
                          </button>
                        </th>
                      )
                    })}
                  </tr>
                </thead>
                <tbody>
                  {sortedHistory.map((record) => (
                    <tr key={record.samplePk}>
                      <td>{formatDateTime(record.timestampGmt)}</td>
                      <td className="table-weight">
                        {formatWeight(record.weightGrams, weightUnit)} {weightUnit}
                      </td>
                      <td>{formatOptional(record.bmi)}</td>
                      <td>
                        {record.bodyFatPercent === null
                          ? '-'
                          : `${formatOptional(record.bodyFatPercent)}%`}
                      </td>
                      <td>
                        {record.bodyWaterPercent === null
                          ? '-'
                          : `${formatOptional(record.bodyWaterPercent)}%`}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          <p className="time-note">
            Dates and times are shown in your browser's local time.
          </p>
        </section>
      </main>

      <footer className="footer">
        <span>Personal health data</span>
        <span>Served by your local backend</span>
      </footer>
    </div>
  )
}

function SyncPanel({ onComplete }: { onComplete: () => void }) {
  const [status, setStatus] = useState<SyncStatus | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [starting, setStarting] = useState(false)
  const [awaiting, setAwaiting] = useState(false)

  useEffect(() => {
    const controller = new AbortController()
    let timer: ReturnType<typeof setTimeout>

    async function poll() {
      try {
        const next = await fetchSyncStatus(controller.signal)
        if (controller.signal.aborted) return
        setStatus(next)
        setError(null)
        if (awaiting && !next.running) {
          setAwaiting(false)
          if (next.inserted !== null && !next.error) {
            onComplete()
          } else if (!next.error) {
            setActionError('Sync status was lost. Check the backend before retrying.')
          }
        }
      } catch (cause: unknown) {
        if (controller.signal.aborted) return
        setError(cause instanceof Error ? cause.message : 'Could not load sync status.')
      }
      if (!controller.signal.aborted) timer = setTimeout(poll, 3000)
    }

    void poll()
    return () => {
      controller.abort()
      clearTimeout(timer)
    }
  }, [awaiting, onComplete])

  async function handleSync() {
    if (!status?.enabled || starting || status.running || awaiting) return
    setStarting(true)
    setActionError(null)
    try {
      await startSync(status.token)
      setAwaiting(true)
    } catch (cause: unknown) {
      setActionError(cause instanceof Error ? cause.message : 'Could not start sync.')
    } finally {
      setStarting(false)
    }
  }

  const busy = starting || awaiting || Boolean(status?.running)

  return (
    <section className="card sync-panel" aria-label="Garmin sync">
      <div>
        <strong>Garmin sync</strong>
        <p className="muted">
          Last successful sync: {status?.lastSuccess ? formatDateTime(Date.parse(status.lastSuccess)) : status ? 'Never' : 'Unavailable'}
        </p>
        {status && !status.enabled && <p className="muted">Web sync is disabled in the backend.</p>}
        {(error || actionError || status?.error) && <p className="sync-error" role="alert">{error || actionError || status?.error}</p>}
        {!busy && !error && !actionError && !status?.error && status?.inserted !== null && status?.inserted !== undefined && (
          <p className="muted">Last sync added {status.inserted} {status.inserted === 1 ? 'record' : 'records'}.</p>
        )}
      </div>
      <button type="button" onClick={handleSync} disabled={busy || !status?.enabled || Boolean(error)}>
        {busy ? 'Syncing...' : 'Sync Garmin'}
      </button>
    </section>
  )
}

interface HistoryChartProps {
  history: Weight[]
  field: ChartField
  onFieldChange: (field: ChartField) => void
  weightUnit: WeightUnit
  isLoading: boolean
  hasError: boolean
}

function HistoryChart({ history, field, onFieldChange, weightUnit, isLoading, hasError }: HistoryChartProps) {
  const selectedLabel = CHART_COLUMNS.find((option) => option.field === field)?.label
  const unit = field === 'weightGrams' ? weightUnit : field === 'bmi' ? '' : '%'
  const points = [...history]
    .sort((a, b) => a.timestampGmt - b.timestampGmt || a.samplePk - b.samplePk)
    .flatMap((record) => {
      const value = record[field]
      return value === null ? [] : [{
        samplePk: record.samplePk,
        timestamp: record.timestampGmt,
        value: field === 'weightGrams' ? convertWeight(value, weightUnit) : value,
      }]
    })

  const minTime = points[0]?.timestamp ?? 0
  const maxTime = points[points.length - 1]?.timestamp ?? 0
  const minValue = points.reduce((min, point) => Math.min(min, point.value), Infinity)
  const maxValue = points.reduce((max, point) => Math.max(max, point.value), -Infinity)
  const padding = minValue === maxValue ? Math.max(Math.abs(minValue) * 0.05, 0.5) : (maxValue - minValue) * 0.1
  const lowerTenths = Math.floor((minValue - padding) * 10)
  const upperTenths = Math.max(Math.ceil((maxValue + padding) * 10), lowerTenths + 2)
  const lower = field === 'weightGrams' ? lowerTenths / 10 : minValue - padding
  const upper = field === 'weightGrams' ? upperTenths / 10 : maxValue + padding
  const x = (timestamp: number) => minTime === maxTime ? 428 : 76 + (timestamp - minTime) / (maxTime - minTime) * 704
  const y = (value: number) => 206 - (value - lower) / (upper - lower) * 170
  const axisFormat = new Intl.NumberFormat(undefined, { minimumFractionDigits: 1, maximumFractionDigits: 6 })

  return (
    <section className="card chart-card" aria-labelledby="chart-heading">
      <div className="chart-heading">
        <div>
          <p className="card-label">YOUR TRENDS</p>
          <h2 id="chart-heading">Measurements over time</h2>
        </div>
        <label className="unit-selector">
          <span>Measurement</span>
          <select value={field} onChange={(event) => {
            const option = CHART_COLUMNS.find((item) => item.field === event.target.value)
            if (option) onFieldChange(option.field)
          }}>
            {CHART_COLUMNS.map((option) => (
              <option key={option.field} value={option.field}>{option.label}</option>
            ))}
          </select>
        </label>
      </div>

      {isLoading ? (
        <div className="empty-state" role="status">Loading chart...</div>
      ) : points.length === 0 ? (
        <div className="empty-state">
          {hasError && history.length === 0
            ? 'Could not load chart data.'
            : `No ${selectedLabel?.toLowerCase()} measurements in this date range.`}
        </div>
      ) : (
        <>
          <div className="chart-scroll">
            <svg
              className="history-chart"
              viewBox="0 0 800 260"
              role="img"
              aria-label={`${selectedLabel} over time${unit ? ` (${unit})` : ''}. Values are listed in the weight history table below.`}
            >
              {[upper, (upper + lower) / 2, lower].map((tick) => (
                <g key={tick}>
                  <line x1="76" x2="780" y1={y(tick)} y2={y(tick)} className="chart-gridline" />
                  <text x="66" y={y(tick)} textAnchor="end" dominantBaseline="middle" className="chart-axis">
                    {field === 'weightGrams' ? formatOptional(tick) : axisFormat.format(tick)}
                  </text>
                </g>
              ))}
              <text x="76" y="20" className="chart-axis">{unit || 'BMI'}</text>
              <text x={minTime === maxTime ? 428 : 76} y="238" textAnchor={minTime === maxTime ? 'middle' : 'start'} className="chart-axis">
                {formatDateTime(minTime)}
              </text>
              {minTime !== maxTime && (
                <text x="780" y="238" textAnchor="end" className="chart-axis">
                  {formatDateTime(maxTime)}
                </text>
              )}
              {points.length > 1 && (
                <polyline
                  className="chart-line"
                  points={points.map((point) => `${x(point.timestamp)},${y(point.value)}`).join(' ')}
                />
              )}
              {points.map((point) => (
                <circle key={point.samplePk} cx={x(point.timestamp)} cy={y(point.value)} r="4" className="chart-point">
                  <title>{`${formatDateTime(point.timestamp)}: ${formatOptional(point.value)}${unit === '%' ? '%' : unit ? ` ${unit}` : ''}`}</title>
                </circle>
              ))}
            </svg>
          </div>
          <p className="time-note">Times are local. Missing values are omitted; hover over a point for details.</p>
        </>
      )}
    </section>
  )
}

interface MetricProps {
  label: string
  value: string
}

function Metric({ label, value }: MetricProps) {
  return (
    <div className="measurement-metric">
      <span>{label}</span>
      <strong>{value}</strong>
    </div>
  )
}

export default App

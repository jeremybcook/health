import { API_BASE_URL } from './weights'

export interface SyncStatus {
  enabled: boolean
  running: boolean
  lastSuccess: string | null
  inserted: number | null
  error: string | null
  token: string
}

export async function fetchSyncStatus(signal?: AbortSignal): Promise<SyncStatus> {
  const response = await fetch(`${API_BASE_URL}/api/sync`, { signal, cache: 'no-store' })
  if (!response.ok) throw new Error(`Could not load sync status (${response.status}).`)
  const data: unknown = await response.json()
  if (typeof data !== 'object' || data === null) throw new Error('Invalid sync status.')
  const status = data as Record<string, unknown>
  if (
    typeof status.enabled !== 'boolean' ||
    typeof status.running !== 'boolean' ||
    (status.lastSuccess !== null && (typeof status.lastSuccess !== 'string' || Number.isNaN(Date.parse(status.lastSuccess)))) ||
    (status.inserted !== null && (typeof status.inserted !== 'number' || !Number.isInteger(status.inserted) || status.inserted < 0)) ||
    (status.error !== null && typeof status.error !== 'string') ||
    typeof status.token !== 'string' || status.token.length === 0
  ) throw new Error('Invalid sync status.')
  return {
    enabled: status.enabled,
    running: status.running,
    lastSuccess: status.lastSuccess,
    inserted: status.inserted,
    error: status.error,
    token: status.token,
  }
}

export async function startSync(token: string): Promise<void> {
  const response = await fetch(`${API_BASE_URL}/api/sync`, {
    method: 'POST',
    headers: { 'X-Sync-Token': token },
  })
  if (response.status === 409) throw new Error('A sync is already running.')
  if (!response.ok) throw new Error(`Could not start sync (${response.status}).`)
}

import type {
  ReadingProgressRecord,
  SyncActionResult,
  SyncState,
  SyncStatus
} from '../shared/types'
import { getConfig, updateConfig } from './store'

const REQUEST_TIMEOUT_MS = 5000
const PUSH_DEBOUNCE_MS = 1500
const SYNC_INTERVAL_MS = 5 * 60 * 1000
const DEFAULT_SERVER_URL = 'https://moyu.liaoym.cloud'

interface RemoteProgress {
  bookId?: unknown
  title?: unknown
  chapter?: unknown
  chapterTitle?: unknown
  ratio?: unknown
  totalChapters?: unknown
  updatedAt?: unknown
  deviceId?: unknown
  deviceName?: unknown
}

interface PullPayload {
  revision?: unknown
  records?: unknown
}

interface PushPayload {
  accepted?: unknown
  revision?: unknown
  record?: unknown
}

export class SyncService {
  private status: SyncStatus = 'idle'
  private message = ''
  private pushTimer: NodeJS.Timeout | null = null
  private running: Promise<SyncActionResult> | null = null
  private started = false

  constructor(
    private readonly onChange: () => void,
    private readonly onRemoteProgress: (bookId: string, record: ReadingProgressRecord) => void = () => {}
  ) {}

  getState(): SyncState {
    const config = getConfig()
    return {
      configured: Boolean(config.syncCode),
      serverUrl: config.syncServerUrl,
      deviceName: config.deviceName,
      status: this.status,
      message: this.message,
      lastSyncAt: config.syncLastSyncAt
    }
  }

  start(): void {
    if (this.started) return
    this.started = true
    setTimeout(() => {
      if (getConfig().syncCode) void this.syncNow()
    }, 1500)
    setInterval(() => {
      if (getConfig().syncCode) void this.syncNow()
    }, SYNC_INTERVAL_MS)
  }

  async syncBeforeOpen(): Promise<void> {
    if (!getConfig().syncCode) return
    let timer: NodeJS.Timeout | null = null
    try {
      await Promise.race([
        this.syncNow().then(
          () => undefined,
          () => undefined
        ),
        new Promise<void>((resolve) => {
          timer = setTimeout(resolve, 1500)
        })
      ])
    } finally {
      if (timer) clearTimeout(timer)
    }
  }

  getSyncCode(): string {
    return getConfig().syncCode
  }

  setSettings(
    serverUrlRaw: string,
    deviceNameRaw: string,
    syncCodeRaw?: string
  ): SyncActionResult {
    const serverUrl = normalizeServerUrl(serverUrlRaw)
    if (!serverUrl) return { ok: false, message: '同步服务地址必须是 http(s) 链接' }
    const deviceName = deviceNameRaw.trim().slice(0, 100)
    if (!deviceName) return { ok: false, message: '请输入设备名称' }
    const syncCode = typeof syncCodeRaw === 'string' ? syncCodeRaw.trim().slice(0, 512) : ''
    const config = getConfig()
    const codeChanged = Boolean(syncCode) && syncCode !== config.syncCode
    const urlChanged = serverUrl !== config.syncServerUrl
    const nextPatch: Parameters<typeof updateConfig>[0] = {
      syncServerUrl: serverUrl,
      deviceName,
      ...(syncCode ? { syncCode } : {}),
      ...(codeChanged || urlChanged
        ? {
            lastSyncRevision: 0,
            syncLastSyncAt: null,
            syncPendingBookIds: Object.keys(config.readerBookProgress).slice(0, 500)
          }
        : {})
    }
    updateConfig(nextPatch)
    this.status = 'idle'
    this.message = ''
    this.onChange()
    return { ok: true, message: '同步设置已保存' }
  }

  async createSpace(serverUrlRaw: string): Promise<SyncActionResult> {
    const serverUrl = normalizeServerUrl(serverUrlRaw)
    if (!serverUrl) return { ok: false, message: '同步服务地址必须是 http(s) 链接' }
    try {
      const response = await this.request(`${serverUrl}/api/v1/spaces`, { method: 'POST' })
      const data = (await response.json()) as { syncCode?: unknown }
      if (typeof data.syncCode !== 'string' || !data.syncCode.startsWith('ms1.')) {
        throw new Error('服务端返回的同步码无效')
      }
      const config = getConfig()
      updateConfig({
        syncServerUrl: serverUrl,
        syncCode: data.syncCode,
        lastSyncRevision: 0,
        syncLastSyncAt: null,
        syncPendingBookIds: Object.keys(config.readerBookProgress).slice(0, 500)
      })
      this.status = 'idle'
      this.message = '已生成同步码，请在手机端填写同一个同步码'
      this.onChange()
      return { ok: true, message: this.message, syncCode: data.syncCode }
    } catch (error) {
      const message = `生成同步码失败：${formatError(error)}`
      this.setStatus('error', message)
      return { ok: false, message }
    }
  }

  onLocalProgressChanged(bookId: string): void {
    if (!bookId || !getConfig().syncCode) return
    const pending = getConfig().syncPendingBookIds
    if (!pending.includes(bookId)) {
      updateConfig({ syncPendingBookIds: [...pending, bookId].slice(0, 500) })
    }
    if (this.pushTimer) clearTimeout(this.pushTimer)
    this.pushTimer = setTimeout(() => {
      this.pushTimer = null
      void this.flushPending().catch(() => undefined)
    }, PUSH_DEBOUNCE_MS)
  }

  syncNow(): Promise<SyncActionResult> {
    if (this.running) return this.running
    const task = this.runSync().finally(() => {
      if (this.running === task) this.running = null
    })
    this.running = task
    return task
  }

  private async runSync(): Promise<SyncActionResult> {
    const config = getConfig()
    if (!config.syncCode) {
      return { ok: false, message: '请先填写同步码' }
    }
    this.setStatus('syncing', '正在同步…')
    try {
      const pullResponse = await this.request(
        `${config.syncServerUrl}/api/v1/progress?since=${encodeURIComponent(
          String(Math.max(0, config.lastSyncRevision || 0))
        )}`,
        { headers: this.authHeaders(config.syncCode) }
      )
      const payload = (await pullResponse.json()) as PullPayload
      const incomingRecords = Array.isArray(payload.records) ? payload.records : []
      const nextProgress = { ...getConfig().readerBookProgress }
      const appliedRecords: ReadingProgressRecord[] = []
      let applied = 0
      for (const raw of incomingRecords) {
        const remote = parseRemoteRecord(raw)
        if (!remote) continue
        const local = nextProgress[remote.bookId]
        if (!local || isRemoteNewer(remote, local)) {
          nextProgress[remote.bookId] = remote
          appliedRecords.push(remote)
          applied += 1
        }
      }
      const revision =
        typeof payload.revision === 'number' && Number.isFinite(payload.revision)
          ? Math.max(0, Math.floor(payload.revision))
          : getConfig().lastSyncRevision
      updateConfig({
        readerBookProgress: nextProgress,
        lastSyncRevision: Math.max(getConfig().lastSyncRevision, revision)
      })
      for (const record of appliedRecords) {
        this.onRemoteProgress(record.bookId, record)
      }
      await this.flushPending()
      updateConfig({ syncLastSyncAt: Date.now() })
      const pendingCount = getConfig().syncPendingBookIds.length
      const message =
        pendingCount > 0
          ? `已同步，仍有 ${pendingCount} 条待上传`
          : applied > 0
            ? `已同步，更新了 ${applied} 条进度`
            : '进度已是最新'
      this.setStatus('ok', message)
      return { ok: true, message }
    } catch (error) {
      const message = `同步失败：${formatError(error)}`
      this.setStatus('error', message)
      return { ok: false, message }
    }
  }

  private async flushPending(): Promise<void> {
    const config = getConfig()
    if (!config.syncCode) return
    const pending = config.syncPendingBookIds.slice()
    if (pending.length === 0) return
    const remaining: string[] = []
    let revision = getConfig().lastSyncRevision
    let failure: unknown = null
    for (let index = 0; index < pending.length; index += 1) {
      const bookId = pending[index]
      const record = getConfig().readerBookProgress[bookId]
      if (!record) continue
      try {
        const response = await this.request(
          `${config.syncServerUrl}/api/v1/progress/${encodeURIComponent(bookId)}`,
          {
            method: 'PUT',
            headers: {
              ...this.authHeaders(config.syncCode),
              'Content-Type': 'application/json'
            },
            body: JSON.stringify(record)
          }
        )
        const payload = (await response.json()) as PushPayload
        if (typeof payload.revision === 'number' && Number.isFinite(payload.revision)) {
          revision = Math.max(revision, Math.floor(payload.revision))
        }
        if (payload.accepted === false) {
          const remote = parseRemoteRecord(payload.record)
          const local = getConfig().readerBookProgress[bookId]
          if (remote && (!local || isRemoteNewer(remote, local))) {
            updateConfig({
              readerBookProgress: {
                ...getConfig().readerBookProgress,
                [bookId]: remote
              }
            })
            this.onRemoteProgress(bookId, remote)
          }
        }
      } catch (error) {
        failure = error
        remaining.push(...pending.slice(index))
        break
      }
    }
    updateConfig({
      syncPendingBookIds: remaining,
      lastSyncRevision: revision
    })
    if (failure) throw failure
  }

  private authHeaders(syncCode: string): Record<string, string> {
    return { Authorization: `Bearer ${syncCode}` }
  }

  private async request(url: string, init: RequestInit): Promise<Response> {
    const controller = new AbortController()
    const timer = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS)
    try {
      const response = await fetch(url, { ...init, signal: controller.signal })
      if (!response.ok) {
        let detail = ''
        try {
          detail = (await response.text()).replace(/\s+/g, ' ').trim().slice(0, 160)
        } catch {
          /* ignore */
        }
        throw new Error(`HTTP ${response.status}${detail ? ` ${detail}` : ''}`)
      }
      return response
    } finally {
      clearTimeout(timer)
    }
  }

  private setStatus(status: SyncStatus, message: string): void {
    this.status = status
    this.message = message
    this.onChange()
  }
}

function normalizeServerUrl(value: string): string {
  const raw = (value || '').trim()
  if (!raw) return DEFAULT_SERVER_URL
  try {
    const url = new URL(raw)
    if (url.protocol !== 'https:' && url.protocol !== 'http:') return ''
    return url.toString().replace(/\/$/, '')
  } catch {
    return ''
  }
}

function parseRemoteRecord(raw: unknown): ReadingProgressRecord | null {
  if (!raw || typeof raw !== 'object') return null
  const data = raw as RemoteProgress
  if (typeof data.bookId !== 'string' || !data.bookId.trim()) return null
  const chapter = Number(data.chapter)
  const ratio = Number(data.ratio)
  const totalChapters = Number(data.totalChapters)
  const updatedAt = Number(data.updatedAt)
  if (!Number.isFinite(chapter) || chapter < 0) return null
  if (!Number.isFinite(updatedAt) || updatedAt < 0) return null
  return {
    bookId: data.bookId.trim().slice(0, 256),
    title: typeof data.title === 'string' ? data.title.trim().slice(0, 300) : '',
    chapter: Math.floor(chapter),
    chapterTitle:
      typeof data.chapterTitle === 'string' ? data.chapterTitle.trim().slice(0, 200) : '',
    ratio: Number.isFinite(ratio) ? Math.min(1, Math.max(0, ratio)) : 0,
    totalChapters:
      Number.isFinite(totalChapters) && totalChapters >= 0 ? Math.floor(totalChapters) : 0,
    updatedAt: Math.floor(updatedAt),
    deviceId: typeof data.deviceId === 'string' ? data.deviceId.trim().slice(0, 128) : '',
    deviceName:
      typeof data.deviceName === 'string' ? data.deviceName.trim().slice(0, 100) : ''
  }
}

function isRemoteNewer(
  remote: ReadingProgressRecord,
  local: ReadingProgressRecord
): boolean {
  if (remote.updatedAt !== local.updatedAt) return remote.updatedAt > local.updatedAt
  return remote.deviceId.localeCompare(local.deviceId) > 0
}

function formatError(error: unknown): string {
  if (error instanceof Error) {
    if (error.name === 'AbortError') return '请求超时'
    if (error.message === 'fetch failed') return '无法连接同步服务'
    return error.message.slice(0, 200)
  }
  return String(error).slice(0, 200)
}

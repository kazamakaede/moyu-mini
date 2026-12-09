export interface DownloaderStatus {
  save_dir: string
  [key: string]: unknown
}

export interface DownloaderPreview {
  book_id: string
  book_name: string
  original_book_name?: string
  author?: string
  description?: string
  chapter_count?: number
  word_count?: number
  cover_url?: string
  [key: string]: unknown
}

export interface DownloaderJobProgress {
  group_done?: number
  group_total?: number
  saved_chapters?: number
  chapter_total?: number
  save_phase?: string
  [key: string]: unknown
}

export interface DownloaderJob {
  id: string
  book_id: string
  title?: string
  author?: string
  state: 'queued' | 'running' | 'done' | 'failed' | 'canceled'
  progress?: DownloaderJobProgress
  message?: string
  format_options?: string[]
  [key: string]: unknown
}

export interface DownloaderLibraryItem {
  rel_path: string
  book_id?: string
  title?: string
  [key: string]: unknown
}

export interface DownloaderServer {
  baseUrl: string
  password: string
}

export class DownloaderApiError extends Error {
  constructor(
    message: string,
    readonly status: number
  ) {
    super(message)
    this.name = 'DownloaderApiError'
  }
}

async function parseError(response: Response): Promise<string> {
  try {
    const text = await response.text()
    if (!text) return `HTTP ${response.status}`
    try {
      const body = JSON.parse(text) as Record<string, unknown>
      const value = body.error ?? body.message ?? body.detail
      if (typeof value === 'string' && value.trim()) return value.trim()
    } catch {
      /* 非 JSON 错误体 */
    }
    return text.trim().slice(0, 300) || `HTTP ${response.status}`
  } catch {
    return `HTTP ${response.status}`
  }
}

export class DownloaderApi {
  constructor(private readonly server: DownloaderServer) {}

  private async request<T>(path: string, init: RequestInit = {}): Promise<T> {
    const headers = new Headers(init.headers)
    if (this.server.password) headers.set('x-tomato-password', this.server.password)
    if (init.body && !headers.has('content-type')) headers.set('content-type', 'application/json')
    let response: Response
    try {
      response = await fetch(`${this.server.baseUrl}${path}`, {
        ...init,
        headers,
        signal: AbortSignal.timeout(20_000)
      })
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error)
      throw new DownloaderApiError(`无法连接番茄下载器：${message}`, 0)
    }
    if (!response.ok) {
      throw new DownloaderApiError(await parseError(response), response.status)
    }
    const text = await response.text()
    if (!text) return undefined as T
    try {
      return JSON.parse(text) as T
    } catch {
      throw new DownloaderApiError('下载器返回了无法解析的数据', response.status)
    }
  }

  async getStatus(): Promise<DownloaderStatus> {
    return this.request<DownloaderStatus>('/api/status')
  }

  async getFullConfig(): Promise<Record<string, unknown>> {
    return this.request<Record<string, unknown>>('/api/config/full')
  }

  async setFullConfig(config: Record<string, unknown>): Promise<void> {
    await this.request('/api/config/full', {
      method: 'POST',
      body: JSON.stringify(config)
    })
  }

  async setConfig(patch: Record<string, unknown>): Promise<void> {
    await this.request('/api/config', {
      method: 'POST',
      body: JSON.stringify(patch)
    })
  }

  async preview(bookIdOrUrl: string): Promise<DownloaderPreview> {
    return this.request<DownloaderPreview>(
      `/api/preview/${encodeURIComponent(bookIdOrUrl)}`
    )
  }

  async createJob(bookId: string): Promise<DownloaderJob> {
    return this.request<DownloaderJob>('/api/jobs', {
      method: 'POST',
      body: JSON.stringify({ book_id: bookId })
    })
  }

  async getJob(id: string): Promise<DownloaderJob | null> {
    const data = await this.request<{ items?: DownloaderJob[] }>(
      `/api/jobs?id=${encodeURIComponent(id)}`
    )
    return Array.isArray(data.items) && data.items.length > 0 ? data.items[0] : null
  }

  async cancelJob(id: string): Promise<void> {
    await this.request(`/api/jobs/${encodeURIComponent(id)}/cancel`, { method: 'POST' })
  }

  async getLibrary(): Promise<DownloaderLibraryItem[]> {
    const data = await this.request<
      { items?: DownloaderLibraryItem[] } | DownloaderLibraryItem[]
    >('/api/library')
    if (Array.isArray(data)) return data
    return Array.isArray(data.items) ? data.items : []
  }
}

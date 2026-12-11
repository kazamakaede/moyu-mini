import { app, net, shell } from 'electron'
import { autoUpdater } from 'electron-updater'
import type { UpdateSource, UpdateState } from '../shared/types'

const GITHUB_FEED_URL =
  'https://github.com/kazamakaede/moyu-mini/releases/latest/download/'
const COS_FEED_URL =
  'https://moyu-mini-1456579384.cos.ap-guangzhou.myqcloud.com/moyu-mini/'
const WEBSITE_URL = 'https://moyu.liaoym.cloud'
const FIRST_CHECK_DELAY_MS = 5000
const CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000
const PROBE_TIMEOUT_MS = 8000

export class UpdateService {
  private state: UpdateState
  private initialized = false
  private lastProgress = -1
  private currentSource: UpdateSource = 'cos'
  private githubBlocked = false
  private customFeedUrl = ''

  constructor(
    private readonly onChange: () => void,
    private readonly getAutoUpdate: () => boolean
  ) {
    this.state = {
      status: 'idle',
      currentVersion: app.getVersion(),
      latestVersion: '',
      progress: 0,
      error: '',
      portable: Boolean(process.env.PORTABLE_EXECUTABLE_FILE),
      supported: app.isPackaged,
      checkedAt: null,
      source: ''
    }
  }

  getState(): UpdateState {
    return this.state
  }

  start(): void {
    if (!this.state.supported) return
    this.init()
    setTimeout(() => this.check(false), FIRST_CHECK_DELAY_MS)
    setInterval(() => this.check(false), CHECK_INTERVAL_MS)
  }

  check(manual = true): void {
    if (!this.state.supported) return
    this.init()
    const status = this.state.status
    if (status === 'checking' || status === 'downloading' || status === 'downloaded') return
    this.set({ status: 'checking', error: '' })
    void this.runCheck(manual)
  }

  download(): void {
    if (!this.state.supported || this.state.portable) return
    if (this.state.status !== 'available') return
    this.lastProgress = -1
    this.set({ status: 'downloading', progress: 0, error: '' })
    void autoUpdater.downloadUpdate().catch((error: unknown) => {
      void this.handleDownloadError(error)
    })
  }

  install(): void {
    if (this.state.status !== 'downloaded') return
    autoUpdater.quitAndInstall(true, true)
  }

  openPage(): void {
    void shell.openExternal(WEBSITE_URL).catch(() => undefined)
  }

  private async runCheck(manual: boolean): Promise<void> {
    const source = await this.pickSource(manual)
    try {
      await this.checkFrom(source)
    } catch (error) {
      if (source === 'github') {
        this.githubBlocked = true
        try {
          await this.checkFrom('cos')
          return
        } catch (fallbackError) {
          this.reportCheckError(fallbackError, manual)
          return
        }
      }
      this.reportCheckError(error, manual)
    }
  }

  private async pickSource(manual: boolean): Promise<UpdateSource> {
    const override = process.env.MOYU_UPDATE_URL
    if (override) {
      this.customFeedUrl = override
      return 'custom'
    }
    // 自动检查记住上次失败的结果，避免每次等探测超时；手动检查重新试 GitHub。
    if (this.githubBlocked && !manual) return 'cos'
    if (await this.probeGithub()) {
      this.githubBlocked = false
      return 'github'
    }
    this.githubBlocked = true
    return 'cos'
  }

  private async probeGithub(): Promise<boolean> {
    const controller = new AbortController()
    const timer = setTimeout(() => controller.abort(), PROBE_TIMEOUT_MS)
    try {
      // HEAD 在部分网络下不可靠，用 1 字节的 Range GET 验证实际下载链路。
      const response = await net.fetch(
        `${GITHUB_FEED_URL}latest.yml?noCache=${Date.now()}`,
        {
          method: 'GET',
          headers: { Range: 'bytes=0-0' },
          signal: controller.signal
        }
      )
      void response.body?.cancel().catch(() => undefined)
      return response.ok
    } catch {
      return false
    } finally {
      clearTimeout(timer)
    }
  }

  private async checkFrom(source: UpdateSource): Promise<void> {
    this.currentSource = source
    this.set({ status: 'checking', source, error: '' })
    autoUpdater.setFeedURL({ provider: 'generic', url: this.feedUrl(source) })
    console.log(`[update] 检查更新源：${source}`)
    await autoUpdater.checkForUpdates()
  }

  private feedUrl(source: UpdateSource): string {
    if (source === 'custom') return this.customFeedUrl
    return source === 'github' ? GITHUB_FEED_URL : COS_FEED_URL
  }

  private async handleDownloadError(error: unknown): Promise<void> {
    const message = this.message(error)
    console.warn('[update] 下载失败', error)
    if (this.currentSource === 'github') {
      this.githubBlocked = true
      try {
        await this.checkFrom('cos')
        if (this.state.status === 'available') {
          this.set({ error: 'GitHub 下载失败，已切换到 COS，请重试下载' })
        }
        return
      } catch (fallbackError) {
        console.warn('[update] COS 兜底检查失败', fallbackError)
      }
    }
    this.set({ status: 'available', error: message })
  }

  private reportCheckError(error: unknown, manual: boolean): void {
    const message = this.message(error)
    console.warn('[update] 检查更新失败', error)
    // 后台静默检查失败不打扰用户，等下一次或手动检查；手动检查才显示错误。
    this.set(manual ? { status: 'error', error: message } : { status: 'idle' })
  }

  private init(): void {
    if (this.initialized || !this.state.supported) return
    this.initialized = true
    autoUpdater.autoDownload = false
    autoUpdater.autoInstallOnAppQuit = true

    autoUpdater.on('checking-for-update', () => {
      this.set({ status: 'checking', error: '' })
    })
    autoUpdater.on('update-available', (info) => {
      this.set({
        status: 'available',
        latestVersion: info.version,
        error: '',
        checkedAt: Date.now()
      })
      if (this.getAutoUpdate() && !this.state.portable) this.download()
    })
    autoUpdater.on('update-not-available', () => {
      this.set({
        status: 'up-to-date',
        latestVersion: this.state.currentVersion,
        error: '',
        checkedAt: Date.now()
      })
    })
    autoUpdater.on('download-progress', (progress) => {
      const percent = Math.round(progress.percent)
      if (percent === this.lastProgress) return
      this.lastProgress = percent
      this.set({ status: 'downloading', progress: percent })
    })
    autoUpdater.on('update-downloaded', () => {
      this.set({ status: 'downloaded', progress: 100 })
    })
    autoUpdater.on('error', (error) => {
      console.warn('[update] 更新器错误', error.message)
    })
  }

  private set(patch: Partial<UpdateState>): void {
    this.state = { ...this.state, ...patch }
    this.onChange()
  }

  private message(error: unknown): string {
    const text = (error instanceof Error ? error.message : String(error)).slice(0, 300)
    if (text.includes('Cannot find channel')) return '更新清单不存在，请稍后再试'
    return text
  }
}

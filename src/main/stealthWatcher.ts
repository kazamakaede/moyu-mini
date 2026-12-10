import { screen } from 'electron'
import { HIDE_DELAY_MS, POLL_MS } from '../shared/constants'
import type { WindowController } from './windowController'

export interface StealthWatcherDeps {
  controller: WindowController
  isEnabled: () => boolean
  onTrigger: () => void
}

export class StealthWatcher {
  private timer: NodeJS.Timeout | null = null
  private outsideSince: number | null = null
  private armed = false
  private suspended = 0

  constructor(private readonly deps: StealthWatcherDeps) {}

  start(): void {
    if (this.timer) return
    this.timer = setInterval(() => this.tick(), POLL_MS)
  }

  stop(): void {
    if (this.timer) clearInterval(this.timer)
    this.timer = null
  }

  suspend(): void {
    this.suspended += 1
    this.outsideSince = null
  }

  resume(): void {
    this.suspended = Math.max(0, this.suspended - 1)
    this.outsideSince = null
  }

  rearm(): void {
    this.outsideSince = null
    this.armed = true
  }

  /** 从托盘唤回时调用：鼠标还在托盘上，先不要因为“在窗口外”而再次隐身。 */
  disarm(): void {
    this.outsideSince = null
    this.armed = false
  }

  private tick(): void {
    try {
      const controller = this.deps.controller
      const cursor = screen.getCursorScreenPoint()

      if (!controller.isVisible()) {
        this.outsideSince = null
        return
      }
      if (controller.getMode() === 'vanished') {
        controller.checkVanishHover(cursor)
        return
      }
      if (controller.getMode() !== 'expanded' || controller.isMinimized()) {
        this.outsideSince = null
        return
      }
      if (!this.deps.isEnabled() || this.suspended > 0) {
        this.outsideSince = null
        return
      }
      if (controller.isCursorInsideWindow(cursor)) {
        this.outsideSince = null
        this.armed = true
        return
      }
      if (!this.armed) return
      if (this.outsideSince === null) {
        this.outsideSince = Date.now()
        return
      }
      if (Date.now() - this.outsideSince < HIDE_DELAY_MS) return
      this.outsideSince = null
      this.armed = false
      this.deps.onTrigger()
    } catch (error) {
      console.warn('[stealthWatcher] 轮询失败', error)
    }
  }
}

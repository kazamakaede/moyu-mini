import { BrowserWindow, screen } from 'electron'
import { join } from 'node:path'
import type { Rect, Theme, WindowMode } from '../shared/types'
import {
  DEFAULT_HEIGHT,
  DEFAULT_WIDTH,
  MIN_HEIGHT,
  MIN_WIDTH
} from '../shared/constants'
import { applySurface } from './surface'
import { applyRoundedCorners } from './roundedCorners'
import { dipRectToPhysical, getWindowRect, physicalRectToDip, setWindowRect } from './nativeWindow'

export interface WindowControllerDeps {
  onStateChange: () => void
  onBoundsChange: (bounds: Rect) => void
  getOpacity: () => number
  getAlwaysOnTop: () => boolean
  getWindowBorder: () => boolean
  getTheme: () => Theme
}

export class WindowController {
  private win: BrowserWindow | null = null
  private mode: WindowMode = 'expanded'
  private expandedPhysical: Rect | null = null
  private vanishRect: Rect | null = null
  private suppressBoundsTracking = false
  private quitting = false
  private tutorialActive = false
  private revealed = false
  private revealTimer: ReturnType<typeof setTimeout> | null = null
  private dragTimer: ReturnType<typeof setInterval> | null = null
  private dragOrigin: {
    cursorX: number
    cursorY: number
    winX: number
    winY: number
    winWidth: number
    winHeight: number
  } | null = null

  constructor(private readonly deps: WindowControllerDeps) {}

  /** 窗口完成首次显示并按物理像素摆好后 resolve，调用方再初始化标签。 */
  create(initialPhysical: Rect | null): Promise<void> {
    const dipGuess = initialPhysical ? physicalRectToDip(initialPhysical) : null
    const savedVisible = dipGuess ? this.ensureVisible(dipGuess) !== null : false
    const bounds =
      dipGuess && savedVisible
        ? dipGuess
        : dipGuess
          ? this.centerOnPrimary(dipGuess)
          : this.defaultBounds()
    const targetPhysical =
      initialPhysical && savedVisible ? initialPhysical : dipRectToPhysical(bounds)
    const win = new BrowserWindow({
      x: bounds.x,
      y: bounds.y,
      width: bounds.width,
      height: bounds.height,
      minWidth: MIN_WIDTH,
      minHeight: MIN_HEIGHT,
      show: false,
      frame: false,
      transparent: true,
      hasShadow: false,
      skipTaskbar: true,
      maximizable: false,
      fullscreenable: false,
      backgroundColor: '#00000000',
      webPreferences: {
        preload: join(__dirname, '../preload/index.js'),
        sandbox: false,
        webviewTag: true,
        // 最小化/托盘隐藏时仍需轮询音频输出设备，确保拔出耳机后立即静音
        backgroundThrottling: false
      }
    })
    this.win = win
    this.expandedPhysical = { ...targetPhysical }
    // 启动期间不读取/重放窗口矩形，等标签恢复完成后再开始跟踪。
    this.suppressBoundsTracking = true

    win.setHasShadow(false)
    applyRoundedCorners(win, this.deps.getWindowBorder())
    this.refresh()

    win.on('resize', () => {
      this.trackBounds()
    })
    win.on('move', () => this.trackBounds())
    win.on('restore', () => {
      this.refresh()
      this.applyCornerStyle()
    })
    win.on('show', () => this.applyCornerStyle())
    win.on('focus', () => this.applyCornerStyle())
    win.on('blur', () => {
      this.endDrag()
      // DWM 在失焦时会恢复默认边框，再应用一次以保持无灰边
      this.applyCornerStyle()
    })
    // 点 × / Alt+F4 只隐藏到托盘；真正退出由 before-quit 的 allowQuit() 放行
    win.on('close', (event) => {
      if (this.quitting) return
      event.preventDefault()
      this.hideToTray()
    })
    win.on('closed', () => {
      this.endDrag()
      this.win = null
    })

    if (process.env['ELECTRON_RENDERER_URL']) {
      const target = new URL(process.env['ELECTRON_RENDERER_URL'])
      target.searchParams.set('theme', this.deps.getTheme())
      void win.loadURL(target.toString())
    } else {
      void win.loadFile(join(__dirname, '../renderer/index.html'), {
        query: { theme: this.deps.getTheme() }
      })
    }

    // webview 只允许阅读器页带 preload；网页 guest 一律去掉 preload 并强制沙箱。
    win.webContents.on('will-attach-webview', (_event, webPreferences) => {
      const preload = typeof webPreferences.preload === 'string' ? webPreferences.preload : ''
      const isReader = /[\\/]preload[\\/]reader\.js$/.test(preload)
      if (!isReader) delete webPreferences.preload
      webPreferences.nodeIntegration = false
      webPreferences.contextIsolation = true
      webPreferences.sandbox = !isReader
    })
    const ready = new Promise<void>((resolve) => {
      win.once('ready-to-show', () => {
        // 此时标签尚未初始化（见 index.ts），窗口里只有 chrome，可以安全地精确设置外框。
        win.setPosition(-32000, -32000)
        win.setOpacity(0)
        win.showInactive()
        // 先让 Chromium 用 DIP 尺寸完成显示流程，再在下一拍用物理像素校正；
        // 直接设置会被随后的显示流程用内部 DIP 尺寸覆盖掉。
        win.setBounds(bounds)
        setTimeout(() => {
          if (!win.isDestroyed()) {
            if (!setWindowRect(win, targetPhysical)) win.setBounds(bounds)
            this.suppressBoundsTracking = false
            this.refresh()
          }
          resolve()
        }, 80)
      })
    })
    return ready
  }

  getWindow(): BrowserWindow | null {
    return this.win
  }

  getMode(): WindowMode {
    return this.mode
  }

  isMinimized(): boolean {
    return this.win?.isMinimized() ?? false
  }

  /** 教程覆盖层期间强制不透明，结束后恢复用户设置的透明度。 */
  setTutorialActive(active: boolean): void {
    this.tutorialActive = active
    this.refresh()
  }

  /** 启动 ui-ready 之后调用：此前 refresh 不会把窗口从 0 透明度提上来。 */
  revealFromStartup(): void {
    this.revealed = true
    this.refresh()
  }

  refresh(): void {
    if (!this.win || this.win.isDestroyed()) return
    applySurface(this.win, {
      mode: this.mode,
      opacity: this.revealed ? (this.tutorialActive ? 1 : this.deps.getOpacity()) : 0,
      alwaysOnTop: this.deps.getAlwaysOnTop()
    })
  }

  applyCornerStyle(): void {
    if (!this.win || this.win.isDestroyed()) return
    applyRoundedCorners(this.win, this.deps.getWindowBorder())
  }

  isCursorInsideWindow(cursor: { x: number; y: number }): boolean {
    if (!this.win || this.win.isDestroyed() || this.mode !== 'expanded') return false
    const rect = this.win.getBounds()
    return (
      cursor.x >= rect.x &&
      cursor.x < rect.x + rect.width &&
      cursor.y >= rect.y &&
      cursor.y < rect.y + rect.height
    )
  }

  vanish(): void {
    const win = this.win
    if (!win || win.isDestroyed() || this.mode !== 'expanded') return
    this.vanishRect = win.getBounds()
    this.expandedPhysical = getWindowRect(win) ?? this.expandedPhysical
    this.mode = 'vanished'
    // 不 hide：透明度归零 + 鼠标穿透，恢复时直接改回透明度，避开窗口出现动画
    win.setIgnoreMouseEvents(true)
    this.refresh()
    this.deps.onStateChange()
  }

  restore(activate = false): void {
    const win = this.win
    if (!win || win.isDestroyed()) return
    if (this.mode !== 'vanished') return
    this.suppressBoundsTracking = true
    this.mode = 'expanded'
    win.setIgnoreMouseEvents(false)
    if (this.expandedPhysical) {
      if (!setWindowRect(win, this.expandedPhysical)) {
        win.setBounds(physicalRectToDip(this.expandedPhysical))
      }
    }
    this.refresh()
    if (activate) win.focus()
    try {
      win.moveTop()
    } catch {
      /* 平台不支持时忽略 */
    }
    this.suppressBoundsTracking = false
    this.deps.onStateChange()
  }

  /** 从托盘或第二次启动唤回窗口（含最小化 / 隐身状态） */
  reveal(): void {
    const win = this.win
    if (!win || win.isDestroyed()) return
    if (this.mode === 'vanished') {
      this.restore(true)
      return
    }
    if (win.isMinimized()) win.restore()
    // 托盘唤回时 Windows 会给窗口做淡入动画；先以 0 透明度显示，
    // 等动画结束再恢复透明度，避免中间几帧露出桌面/后面的窗口。
    if (this.revealTimer) clearTimeout(this.revealTimer)
    win.setOpacity(0)
    win.showInactive()
    this.revealTimer = setTimeout(() => {
      this.revealTimer = null
      if (!this.win || this.win.isDestroyed()) return
      this.refresh()
      this.win.focus()
    }, 350)
  }

  checkVanishHover(cursor: { x: number; y: number }): boolean {
    if (this.mode !== 'vanished' || !this.vanishRect) return false
    const rect = this.vanishRect
    const inside =
      cursor.x >= rect.x &&
      cursor.x < rect.x + rect.width &&
      cursor.y >= rect.y &&
      cursor.y < rect.y + rect.height
    if (inside) this.restore(false)
    return inside
  }

  startDrag(): void {
    const win = this.win
    if (!win || win.isDestroyed() || this.mode !== 'expanded' || this.dragTimer) return
    const cursor = screen.dipToScreenPoint(screen.getCursorScreenPoint())
    const physical = getWindowRect(win) ?? dipRectToPhysical(win.getBounds())
    this.dragOrigin = {
      cursorX: cursor.x,
      cursorY: cursor.y,
      winX: physical.x,
      winY: physical.y,
      winWidth: physical.width,
      winHeight: physical.height
    }
    this.dragTimer = setInterval(() => {
      const origin = this.dragOrigin
      const current = this.win
      if (!origin || !current || current.isDestroyed()) {
        this.endDrag()
        return
      }
      const point = screen.dipToScreenPoint(screen.getCursorScreenPoint())
      const target = {
        x: origin.winX + (point.x - origin.cursorX),
        y: origin.winY + (point.y - origin.cursorY),
        width: origin.winWidth,
        height: origin.winHeight
      }
      // 物理像素移动 + 每帧锁定外框尺寸：DIP setBounds 把尺寸当内容区再换算，
      // 在最小宽度上每拖一帧都会长几像素。
      if (!setWindowRect(current, target)) current.setBounds(physicalRectToDip(target))
    }, 16)
  }

  endDrag(): void {
    const win = this.win
    const origin = this.dragOrigin
    if (this.dragTimer) {
      clearInterval(this.dragTimer)
      this.dragTimer = null
    }
    this.dragOrigin = null
    if (!win || win.isDestroyed() || !origin) return
    const current = getWindowRect(win) ?? dipRectToPhysical(win.getBounds())
    if (current.width !== origin.winWidth || current.height !== origin.winHeight) {
      const target = {
        x: current.x,
        y: current.y,
        width: origin.winWidth,
        height: origin.winHeight
      }
      if (!setWindowRect(win, target)) win.setBounds(physicalRectToDip(target))
    }
  }

  /** 界面 × / Alt+F4：隐藏到托盘，进程继续驻留，托盘菜单可再唤回 */
  hideToTray(): void {
    const win = this.win
    if (!win || win.isDestroyed()) return
    if (this.revealTimer) {
      clearTimeout(this.revealTimer)
      this.revealTimer = null
    }
    this.trackBounds()
    this.endDrag()
    win.hide()
  }

  /** 真正退出前调用，放行窗口关闭 */
  allowQuit(): void {
    this.quitting = true
  }

  /** 退出前显式保存最后一次窗口尺寸，避免只依赖 resize 事件。 */
  persistBounds(): void {
    this.trackBounds()
  }

  isVisible(): boolean {
    return !!this.win && !this.win.isDestroyed() && this.win.isVisible()
  }

  private trackBounds(): void {
    if (this.suppressBoundsTracking || !this.win || this.win.isDestroyed()) return
    if (this.mode !== 'expanded') return
    const physical = getWindowRect(this.win) ?? dipRectToPhysical(this.win.getBounds())
    this.expandedPhysical = physical
    this.deps.onBoundsChange(physical)
  }

  private defaultBounds(): Rect {
    const area = screen.getPrimaryDisplay().workArea
    const width = Math.min(DEFAULT_WIDTH, area.width)
    const height = Math.min(DEFAULT_HEIGHT, area.height)
    return {
      x: Math.round(area.x + (area.width - width) / 2),
      y: Math.round(area.y + (area.height - height) / 2),
      width,
      height
    }
  }

  private ensureVisible(bounds: Rect | null): Rect | null {
    if (!bounds) return null
    const visible = screen.getAllDisplays().some((display) => {
      const area = display.workArea
      return (
        bounds.x < area.x + area.width &&
        bounds.x + bounds.width > area.x &&
        bounds.y < area.y + area.height &&
        bounds.y + bounds.height > area.y
      )
    })
    return visible ? bounds : null
  }

  /** 保存的位置可能在已断开的显示器上。此时保留宽高，把窗口居中到主屏。 */
  private centerOnPrimary(bounds: Rect): Rect {
    const area = screen.getPrimaryDisplay().workArea
    const width = Math.min(bounds.width, area.width)
    const height = Math.min(bounds.height, area.height)
    return {
      x: Math.round(area.x + (area.width - width) / 2),
      y: Math.round(area.y + (area.height - height) / 2),
      width,
      height
    }
  }
}

import { BrowserWindow, screen } from 'electron'
import { join } from 'node:path'
import type { Rect, WindowMode } from '../shared/types'
import {
  DEFAULT_HEIGHT,
  DEFAULT_WIDTH,
  MIN_HEIGHT,
  MIN_WIDTH,
  WINDOW_CORNER_RADIUS
} from '../shared/constants'
import { applySurface } from './surface'

export interface WindowControllerDeps {
  onStateChange: () => void
  onBoundsChange: (bounds: Rect) => void
  getOpacity: () => number
  getAlwaysOnTop: () => boolean
}

export class WindowController {
  private win: BrowserWindow | null = null
  private mode: WindowMode = 'expanded'
  private expandedBounds: Rect | null = null
  private vanishRect: Rect | null = null
  private suppressBoundsTracking = false
  private shapeTimer: ReturnType<typeof setTimeout> | null = null
  private quitting = false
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

  create(initialBounds: Rect | null): void {
    const bounds = this.ensureVisible(initialBounds) ?? this.defaultBounds()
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
        sandbox: false
      }
    })
    this.win = win
    this.expandedBounds = { ...bounds }

    win.setHasShadow(false)
    this.refresh()
    this.applyWindowShape()

    win.on('resize', () => {
      this.trackBounds()
      this.applyWindowShape()
    })
    win.on('move', () => {
      this.trackBounds()
      this.scheduleShapeRefresh()
    })
    win.on('restore', () => this.refresh())
    win.on('blur', () => this.endDrag())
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
      void win.loadURL(process.env['ELECTRON_RENDERER_URL'])
    } else {
      void win.loadFile(join(__dirname, '../renderer/index.html'))
    }
    win.once('ready-to-show', () => {
      // 先在屏幕外以 0 透明度显示，再摆回目标位置：首次出现的窗口动画也看不到
      const target = win.getBounds()
      win.setPosition(-32000, -32000)
      win.setOpacity(0)
      win.showInactive()
      win.setBounds(target)
      this.refresh()
    })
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

  refresh(): void {
    if (!this.win || this.win.isDestroyed()) return
    applySurface(this.win, {
      mode: this.mode,
      opacity: this.deps.getOpacity(),
      alwaysOnTop: this.deps.getAlwaysOnTop()
    })
    // 显示器 DPI 变化后窗口区域会失配（跨屏后内容被裁），跟着重设
    this.applyWindowShape()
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
    win.setMinimumSize(MIN_WIDTH, MIN_HEIGHT)
    if (this.expandedBounds) win.setBounds(this.expandedBounds)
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
    win.show()
    win.focus()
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

  minimize(): void {
    if (this.win && !this.win.isDestroyed() && this.mode === 'expanded') this.win.minimize()
  }

  startDrag(): void {
    const win = this.win
    if (!win || win.isDestroyed() || this.mode !== 'expanded' || this.dragTimer) return
    const cursor = screen.getCursorScreenPoint()
    const bounds = win.getBounds()
    this.dragOrigin = {
      cursorX: cursor.x,
      cursorY: cursor.y,
      winX: bounds.x,
      winY: bounds.y,
      winWidth: bounds.width,
      winHeight: bounds.height
    }
    this.dragTimer = setInterval(() => {
      const origin = this.dragOrigin
      const current = this.win
      if (!origin || !current || current.isDestroyed()) {
        this.endDrag()
        return
      }
      const point = screen.getCursorScreenPoint()
      // 只用 setPosition 移动时，Windows 在非整数 DPI 下会逐帧放大窗口；每帧显式锁定尺寸
      current.setBounds({
        x: origin.winX + (point.x - origin.cursorX),
        y: origin.winY + (point.y - origin.cursorY),
        width: origin.winWidth,
        height: origin.winHeight
      })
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
    const bounds = win.getBounds()
    if (bounds.width !== origin.winWidth || bounds.height !== origin.winHeight) {
      win.setBounds({
        x: bounds.x,
        y: bounds.y,
        width: origin.winWidth,
        height: origin.winHeight
      })
    }
  }

  /** 界面 × / Alt+F4：隐藏到托盘，进程继续驻留，托盘菜单可再唤回 */
  hideToTray(): void {
    const win = this.win
    if (!win || win.isDestroyed()) return
    this.trackBounds()
    this.endDrag()
    win.hide()
  }

  /** 真正退出前调用，放行窗口关闭 */
  allowQuit(): void {
    this.quitting = true
  }

  isVisible(): boolean {
    return !!this.win && !this.win.isDestroyed() && this.win.isVisible()
  }

  private trackBounds(): void {
    if (this.suppressBoundsTracking || !this.win || this.win.isDestroyed()) return
    if (this.mode !== 'expanded') return
    this.expandedBounds = this.win.getBounds()
    this.deps.onBoundsChange(this.expandedBounds)
  }

  /** 跨显示器移动后 DPI 可能变化，停下再重设一次窗口形状；拖动中每帧重设会闪 */
  private scheduleShapeRefresh(): void {
    if (this.shapeTimer) clearTimeout(this.shapeTimer)
    this.shapeTimer = setTimeout(() => {
      this.shapeTimer = null
      this.applyWindowShape()
    }, 120)
  }

  /** 用窗口区域把四角裁成圆角；网页视图是原生视图，只能靠窗口区域裁剪 */
  private applyWindowShape(): void {
    const win = this.win
    if (!win || win.isDestroyed()) return
    try {
      const bounds = win.getBounds()
      win.setShape(roundedRectRects(bounds.width, bounds.height, WINDOW_CORNER_RADIUS))
    } catch (error) {
      console.warn('[windowController] 设置窗口圆角失败', error)
    }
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
}

/** 用逐行矩形拼出圆角矩形，供 setShape 使用 */
function roundedRectRects(
  width: number,
  height: number,
  radius: number
): { x: number; y: number; width: number; height: number }[] {
  const r = Math.max(0, Math.min(radius, Math.floor(Math.min(width, height) / 2)))
  if (r === 0) return [{ x: 0, y: 0, width, height }]
  const rects: { x: number; y: number; width: number; height: number }[] = []
  for (let y = 0; y < r; y++) {
    const dy = r - y - 0.5
    const inset = Math.max(0, Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy))))
    rects.push({ x: inset, y, width: Math.max(0, width - inset * 2), height: 1 })
  }
  rects.push({ x: 0, y: r, width, height: Math.max(0, height - r * 2) })
  for (let y = height - r; y < height; y++) {
    const dy = y - (height - r) + 0.5
    const inset = Math.max(0, Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy))))
    rects.push({ x: inset, y, width: Math.max(0, width - inset * 2), height: 1 })
  }
  return rects
}

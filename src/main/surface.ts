import type { BaseWindow } from 'electron'
import type { WindowMode } from '../shared/types'
import { OPACITY_MAX, OPACITY_MIN } from '../shared/constants'

export interface SurfaceOptions {
  mode: WindowMode
  opacity: number
  alwaysOnTop: boolean
}

export function clampOpacity(value: number): number {
  if (!Number.isFinite(value)) return OPACITY_MAX
  return Math.min(OPACITY_MAX, Math.max(OPACITY_MIN, value))
}

export function applySurface(win: BaseWindow, options: SurfaceOptions): void {
  try {
    // 阴影会勾出窗口矩形轮廓，透明窗必须关掉
    win.setHasShadow(false)
    win.setAlwaysOnTop(options.alwaysOnTop, 'floating')
    // 程序图标常驻托盘，任务栏不出现按钮，隐身时也就没有任务栏动画
    win.setSkipTaskbar(true)
    // 隐身不隐藏窗口，只把透明度归零：避免系统的窗口出现动画
    win.setOpacity(options.mode === 'vanished' ? 0 : clampOpacity(options.opacity))
  } catch (error) {
    console.warn('[surface] 应用窗口属性失败', error)
  }
}

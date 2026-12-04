import koffi from 'koffi'
import type { BrowserWindow } from 'electron'

const DWMWA_WINDOW_CORNER_PREFERENCE = 33
const DWMWCP_ROUND = 2

type SetWindowAttribute = (
  hwnd: bigint,
  attribute: number,
  value: Buffer,
  size: number
) => number

let setWindowAttribute: SetWindowAttribute | null = null

/**
 * Win11 原生圆角：由 DWM 按窗口实际 DPI 在合成层渲染，自带抗锯齿。
 * 替代原先用 setShape 逐行矩形拼圆角的方案（HiDPI 有锯齿、跨屏 DPI 变化会失配）。
 */
export function applyRoundedCorners(win: BrowserWindow): boolean {
  try {
    if (!setWindowAttribute) {
      const dwmapi = koffi.load('dwmapi.dll')
      setWindowAttribute = dwmapi.func(
        'int DwmSetWindowAttribute(uintptr_t hwnd, uint32 dwAttribute, void *pvAttribute, uint32 cbAttribute)'
      ) as SetWindowAttribute
    }
    const handle = win.getNativeWindowHandle()
    if (handle.length < 8) return false
    const hwnd = handle.readBigUInt64LE(0)
    const value = Buffer.alloc(4)
    value.writeInt32LE(DWMWCP_ROUND, 0)
    return setWindowAttribute(hwnd, DWMWA_WINDOW_CORNER_PREFERENCE, value, 4) === 0
  } catch (error) {
    console.warn('[roundedCorners] DWM 圆角设置失败', error)
    return false
  }
}

import koffi from 'koffi'
import type { BrowserWindow } from 'electron'

const DWMWA_WINDOW_CORNER_PREFERENCE = 33
const DWMWA_BORDER_COLOR = 34
const DWMWCP_ROUND = 2
const DWMWA_COLOR_DEFAULT = 0xffffffff
const DWMWA_COLOR_NONE = 0xfffffffe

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
export function applyRoundedCorners(win: BrowserWindow, showBorder = false): boolean {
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
    const corner = Buffer.alloc(4)
    corner.writeUInt32LE(DWMWCP_ROUND, 0)
    const cornerOk = setWindowAttribute(hwnd, DWMWA_WINDOW_CORNER_PREFERENCE, corner, 4) === 0
    const border = Buffer.alloc(4)
    border.writeUInt32LE(showBorder ? DWMWA_COLOR_DEFAULT : DWMWA_COLOR_NONE, 0)
    const borderOk = setWindowAttribute(hwnd, DWMWA_BORDER_COLOR, border, 4) === 0
    if (!cornerOk) console.warn('[roundedCorners] DWM 圆角设置失败')
    if (!borderOk) console.warn('[roundedCorners] DWM 边框颜色设置失败')
    return cornerOk
  } catch (error) {
    console.warn('[roundedCorners] DWM 圆角设置失败', error)
    return false
  }
}

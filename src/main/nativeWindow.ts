import koffi from 'koffi'
import type { BrowserWindow } from 'electron'
import { screen } from 'electron'
import type { Rect } from '../shared/types'

const SWP_NOZORDER = 0x0004
const SWP_NOACTIVATE = 0x0010
const SWP_NOOWNERZORDER = 0x0200

interface NativeWindowApi {
  getRect(hwnd: bigint): Rect | null
  setRect(hwnd: bigint, rect: Rect): boolean
}

let api: NativeWindowApi | null | undefined

function loadApi(): NativeWindowApi | null {
  if (api !== undefined) return api
  try {
    const user32 = koffi.load('user32.dll')
    koffi.struct('MoyuWindowRect', {
      left: 'int',
      top: 'int',
      right: 'int',
      bottom: 'int'
    })
    const getWindowRect = user32.func(
      'bool GetWindowRect(uintptr_t hwnd, _Out_ MoyuWindowRect *rect)'
    )
    const setWindowPos = user32.func(
      'bool SetWindowPos(uintptr_t hwnd, uintptr_t insertAfter, int x, int y, int cx, int cy, uint flags)'
    )
    api = {
      getRect(hwnd) {
        const rect = { left: 0, top: 0, right: 0, bottom: 0 }
        if (!getWindowRect(hwnd, rect)) return null
        return {
          x: rect.left,
          y: rect.top,
          width: rect.right - rect.left,
          height: rect.bottom - rect.top
        }
      },
      setRect(hwnd, rect) {
        return (
          setWindowPos(
            hwnd,
            0,
            rect.x,
            rect.y,
            rect.width,
            rect.height,
            SWP_NOZORDER | SWP_NOACTIVATE | SWP_NOOWNERZORDER
          ) !== 0
        )
      }
    }
  } catch (error) {
    console.warn('[nativeWindow] user32 不可用，回退到 Electron 尺寸接口', error)
    api = null
  }
  return api
}

function handleOf(win: BrowserWindow): bigint | null {
  try {
    const handle = win.getNativeWindowHandle()
    if (handle.length < 8) return null
    return handle.readBigUInt64LE(0)
  } catch {
    return null
  }
}

/** 读取窗口在屏幕坐标系里的物理像素矩形（Windows 边框/DPI 换算的误差源头）。 */
export function getWindowRect(win: BrowserWindow): Rect | null {
  const native = loadApi()
  const hwnd = handleOf(win)
  if (!native || hwnd === null) return null
  try {
    return native.getRect(hwnd)
  } catch {
    return null
  }
}

/** 用 SetWindowPos 直接按物理像素设置外框，绕开 Electron 的 DIP 往返换算。 */
export function setWindowRect(win: BrowserWindow, rect: Rect): boolean {
  const native = loadApi()
  const hwnd = handleOf(win)
  if (!native || hwnd === null) return false
  if (rect.width < 1 || rect.height < 1) return false
  try {
    return native.setRect(hwnd, rect)
  } catch {
    return false
  }
}

export function dipRectToPhysical(rect: Rect): Rect {
  const point = screen.dipToScreenPoint({ x: rect.x, y: rect.y })
  const display = screen.getDisplayNearestPoint({ x: rect.x, y: rect.y })
  const scale = display.scaleFactor || 1
  return {
    x: point.x,
    y: point.y,
    width: Math.round(rect.width * scale),
    height: Math.round(rect.height * scale)
  }
}

export function physicalRectToDip(rect: Rect): Rect {
  const point = screen.screenToDipPoint({ x: rect.x, y: rect.y })
  const display = screen.getDisplayNearestPoint(point)
  const scale = display.scaleFactor || 1
  return {
    x: Math.round(point.x),
    y: Math.round(point.y),
    width: Math.round(rect.width / scale),
    height: Math.round(rect.height / scale)
  }
}

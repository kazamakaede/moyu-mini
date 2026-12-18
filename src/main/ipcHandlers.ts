import { dialog, ipcMain } from 'electron'
import { IPC } from '../shared/ipc'
import type { AppState, FanqieFormat, ThemeMode } from '../shared/types'
import type { WindowController } from './windowController'
import type { TabManager } from './tabManager'
import type { AudioController } from './audioService'
import type { FanqieDownloadService } from './fanqie/downloadService'
import type { UpdateService } from './updateService'
import { clampOpacity } from './surface'
import {
  flushConfig,
  getConfig,
  resolveTheme,
  sanitizeCustomSearchName,
  sanitizeCustomSearchUrl,
  sanitizeFanqieFormat,
  sanitizePath,
  sanitizeSearchEngine,
  sanitizeStartPageUrl,
  updateConfig
} from './store'
import { pickBookPath, readBookFile } from './readerService'
import {
  FANQIE_SHELF_URL,
  BILIBILI_URL,
  READER_FONT_MAX,
  READER_FONT_MIN,
  READER_LINE_MAX,
  READER_LINE_MIN
} from '../shared/constants'

export interface IpcDeps {
  controller: WindowController
  tabs: TabManager
  audio: AudioController
  fanqieDownload: FanqieDownloadService
  updates: UpdateService
  buildState: () => AppState
  onChange: () => void
  openTutorial: () => void
  finishTutorial: () => void
}

export function registerIpc(deps: IpcDeps): void {
  const { controller, tabs, audio, fanqieDownload, onChange } = deps

  ipcMain.handle(IPC.getState, () => deps.buildState())

  ipcMain.handle(IPC.navigate, (_event, url: unknown) => {
    tabs.navigate(String(url ?? ''))
  })
  ipcMain.handle(IPC.back, () => {
    tabs.goBack()
    onChange()
  })
  ipcMain.handle(IPC.forward, () => {
    tabs.goForward()
    onChange()
  })
  ipcMain.handle(IPC.reload, () => {
    tabs.reload()
    onChange()
  })
  ipcMain.handle(IPC.newTab, () => {
    tabs.create('')
  })
  ipcMain.handle(IPC.closeTab, (_event, id: unknown) => {
    tabs.close(Number(id))
  })
  ipcMain.handle(IPC.activateTab, (_event, id: unknown) => {
    tabs.activate(Number(id))
  })
  ipcMain.on(IPC.tabRegisterView, (event, tabId: unknown, webContentsId: unknown) => {
    const win = controller.getWindow()
    if (!win || event.sender !== win.webContents) return
    tabs.attachView(Number(tabId), Number(webContentsId))
  })
  ipcMain.on(IPC.startWindowDrag, () => controller.startDrag())
  ipcMain.on(IPC.endWindowDrag, () => controller.endDrag())

  ipcMain.handle(IPC.setOpacity, (_event, value: unknown) => {
    const opacity = clampOpacity(Number(value))
    updateConfig({ opacity })
    controller.refresh()
    onChange()
  })

  ipcMain.handle(IPC.setAlwaysOnTop, (_event, value: unknown) => {
    updateConfig({ alwaysOnTop: value === true })
    controller.refresh()
    onChange()
  })

  ipcMain.handle(IPC.setStealthEnabled, (_event, value: unknown) => {
    const enabled = value === true
    updateConfig({ stealthEnabled: enabled })
    if (!enabled) controller.restore(false)
    onChange()
  })

  ipcMain.handle(IPC.setWindowBorder, (_event, value: unknown) => {
    updateConfig({ windowBorderEnabled: value === true })
    controller.applyCornerStyle()
    onChange()
  })

  ipcMain.handle(IPC.setTheme, (_event, value: unknown) => {
    const themeMode: ThemeMode =
      value === 'system' ? 'system' : value === 'dark' ? 'dark' : 'light'
    const theme = resolveTheme(themeMode)
    updateConfig({ themeMode, theme })
    tabs.applyTheme(theme)
    onChange()
  })

  ipcMain.handle(IPC.openLocalFile, async (_event, path: unknown) => {
    const win = controller.getWindow()
    try {
      let target = typeof path === 'string' && path.length > 0 ? path : ''
      if (!target) {
        const picked = await pickBookPath(win)
        if (!picked) return false
        target = picked.path
      }
      tabs.openReader(await readBookFile(target))
      return true
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error)
      if (win) {
        await dialog.showMessageBox(win, {
          type: 'error',
          title: '打开失败',
          message: '无法打开这个文件',
          detail: message
        })
      }
      return false
    }
  })

  ipcMain.handle(IPC.openFanqie, () => {
    tabs.create(FANQIE_SHELF_URL)
  })

  ipcMain.handle(IPC.openBilibili, () => {
    tabs.create(BILIBILI_URL)
  })

  ipcMain.handle(IPC.openSettings, () => {
    tabs.openSettings()
    const win = controller.getWindow()
    if (tabs.isSettingsOpen()) win?.webContents.focus()
    else tabs.focusActive()
  })

  ipcMain.handle(IPC.tutorialOpen, () => {
    deps.openTutorial()
  })

  ipcMain.on(IPC.tutorialFinish, () => {
    deps.finishTutorial()
  })

  ipcMain.handle(IPC.updateCheck, () => {
    deps.updates.check(true)
  })

  ipcMain.handle(IPC.updateDownload, () => {
    deps.updates.download()
  })

  ipcMain.on(IPC.updateInstall, () => {
    deps.updates.install()
  })

  ipcMain.handle(IPC.updateSetAuto, (_event, value: unknown) => {
    const autoUpdate = value === true
    updateConfig({ autoUpdate })
    if (autoUpdate) deps.updates.download()
    onChange()
  })

  ipcMain.handle(IPC.updateOpenPage, () => {
    deps.updates.openPage()
  })

  ipcMain.handle(
    IPC.setSearchEngine,
    (_event, engine: unknown, name: unknown, url: unknown) => {
      updateConfig({
        searchEngine: sanitizeSearchEngine(engine),
        customSearchName: sanitizeCustomSearchName(name),
        customSearchUrl: sanitizeCustomSearchUrl(url)
      })
      onChange()
    }
  )

  ipcMain.handle(IPC.setStartPage, (_event, url: unknown) => {
    updateConfig({ startPageUrl: sanitizeStartPageUrl(url) })
    onChange()
  })

  ipcMain.handle(IPC.setRestoreTabs, (_event, value: unknown) => {
    const restore = value !== false
    updateConfig({ restoreTabsOnLaunch: restore })
    if (restore) updateConfig({ tabs: tabs.getUrls() })
    onChange()
  })

  ipcMain.on(IPC.audioReportOutput, (_event, label: unknown, outputs: unknown) => {
    audio.report(label, outputs)
  })

  ipcMain.handle(IPC.audioSetMuted, (_event, value: unknown) => {
    audio.setMuted(value === true)
  })

  ipcMain.handle(IPC.audioSetSafeDevice, (_event, label: unknown) => {
    audio.setSafeDevice(label)
  })

  ipcMain.handle(IPC.fanqieResolve, async () => {
    await fanqieDownload.resolve()
  })

  ipcMain.handle(IPC.fanqieStart, async (_event, value: unknown) => {
    const format: FanqieFormat =
      value === 'txt' || value === 'both' ? value : sanitizeFanqieFormat(value)
    await fanqieDownload.start(format)
  })

  ipcMain.handle(IPC.fanqieCancel, async () => {
    await fanqieDownload.cancel()
  })

  ipcMain.handle(IPC.fanqieProbe, () => fanqieDownload.probe())

  ipcMain.handle(IPC.fanqieSetFormat, (_event, value: unknown) => {
    updateConfig({ fanqieFormat: sanitizeFanqieFormat(value) })
    onChange()
  })

  ipcMain.handle(IPC.fanqieShowError, async () => {
    const win = controller.getWindow()
    const state = fanqieDownload.getState()
    if (!win) return
    await dialog.showMessageBox(win, {
      type: 'error',
      title: '番茄下载失败',
      message: state.error || state.message || '未知错误',
      buttons: ['确定']
    })
  })

  ipcMain.handle(IPC.fanqiePickDownloader, async () => {
    const win = controller.getWindow()
    const options = {
      title: '选择番茄下载器',
      properties: ['openFile' as const],
      filters: [{ name: '可执行文件', extensions: ['exe'] }]
    }
    const result = win
      ? await dialog.showOpenDialog(win, options)
      : await dialog.showOpenDialog(options)
    if (result.canceled || result.filePaths.length === 0) return false
    updateConfig({ fanqieDownloaderPath: sanitizePath(result.filePaths[0]) })
    onChange()
    return true
  })

  ipcMain.handle(IPC.fanqiePickSaveDir, async () => {
    const win = controller.getWindow()
    const options = {
      title: '选择番茄小说保存目录',
      properties: ['openDirectory' as const, 'createDirectory' as const]
    }
    const result = win
      ? await dialog.showOpenDialog(win, options)
      : await dialog.showOpenDialog(options)
    if (result.canceled || result.filePaths.length === 0) return false
    updateConfig({ fanqieSaveDir: sanitizePath(result.filePaths[0]) })
    onChange()
    return true
  })

  ipcMain.handle(IPC.readerGetData, (event) => {
    return tabs.getReaderDataByWebContents(event.sender.id)
  })

  ipcMain.handle(IPC.readerGetState, (_event, path: unknown) => {
    const config = getConfig()
    const key = String(path ?? '')
    return {
      fontSize: config.readerFontSize,
      lineHeight: config.readerLineHeight,
      progress: config.readerProgress[key] ?? null
    }
  })

  ipcMain.handle(IPC.readerSaveProgress, (_event, path: unknown, progress: unknown) => {
    const key = String(path ?? '')
    if (!key) return
    const data = (progress ?? {}) as { chapter?: unknown; ratio?: unknown }
    const chapter = Number(data.chapter)
    const ratio = Number(data.ratio)
    if (!Number.isFinite(chapter) || chapter < 0) return
    updateConfig({
      readerProgress: {
        ...getConfig().readerProgress,
        [key]: {
          chapter: Math.floor(chapter),
          ratio: Number.isFinite(ratio) ? Math.min(1, Math.max(0, ratio)) : 0
        }
      }
    })
  })

  ipcMain.handle(IPC.readerSetTypography, (_event, fontSize: unknown, lineHeight: unknown) => {
    const size = Number(fontSize)
    const line = Number(lineHeight)
    updateConfig({
      readerFontSize: Number.isFinite(size)
        ? Math.min(READER_FONT_MAX, Math.max(READER_FONT_MIN, size))
        : 18,
      readerLineHeight: Number.isFinite(line)
        ? Math.min(READER_LINE_MAX, Math.max(READER_LINE_MIN, line))
        : 1.8
    })
  })

  ipcMain.handle(IPC.readerSetImmersive, (event, value: unknown) => {
    tabs.setReaderImmersive(event.sender.id, value === true)
  })

  ipcMain.handle(IPC.close, () => {
    flushConfig()
    controller.hideToTray()
  })
}

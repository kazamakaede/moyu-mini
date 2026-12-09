import { app, screen } from 'electron'
import type { AppState, ReaderTabRef, Rect } from '../shared/types'
import { IPC } from '../shared/ipc'
import { flushConfig, getConfig, initStore, updateConfig } from './store'
import { WindowController } from './windowController'
import { TabManager } from './tabManager'
import { AudioController } from './audioService'
import { FanqieDownloadService } from './fanqie/downloadService'
import { StealthWatcher } from './stealthWatcher'
import { registerIpc } from './ipcHandlers'
import { createTray, destroyTray, isTrayCreated } from './tray'
import { installFanqieUserAgent } from './fanqieService'
import { readBookFile } from './readerService'

let controller!: WindowController
let tabs!: TabManager
let audio!: AudioController
let fanqieDownload!: FanqieDownloadService
let watcher!: StealthWatcher
let restoringReaderTabs = false

function buildState(): AppState {
  const config = getConfig()
  return {
    mode: controller.getMode(),
    opacity: config.opacity,
    alwaysOnTop: config.alwaysOnTop,
    stealthEnabled: config.stealthEnabled,
    windowBorderEnabled: config.windowBorderEnabled,
    theme: config.theme,
    searchEngine: config.searchEngine,
    customSearchName: config.customSearchName,
    customSearchUrl: config.customSearchUrl,
    startPageUrl: config.startPageUrl,
    restoreTabsOnLaunch: config.restoreTabsOnLaunch,
    ...audio.getState(),
    fanqieDownload: fanqieDownload.getState(),
    fanqieDownloaderPath: config.fanqieDownloaderPath,
    fanqieSaveDir: config.fanqieSaveDir,
    fanqieFormat: config.fanqieFormat,
    tabs: tabs.list(),
    activeTabId: tabs.getActiveId(),
    canGoBack: tabs.canGoBack(),
    canGoForward: tabs.canGoForward()
  }
}

function broadcast(): void {
  const win = controller.getWindow()
  if (!win || win.isDestroyed()) return
  if (getConfig().restoreTabsOnLaunch && !restoringReaderTabs) {
    updateConfig({ tabs: tabs.getUrls(), readerTabs: tabs.getReaderTabs() })
  }
  const state = buildState()
  win.webContents.send(IPC.stateChanged, state)
  tabs.sendToSettings(IPC.stateChanged, state)
}

async function restoreReaderTabs(items: ReaderTabRef[]): Promise<void> {
  for (const item of items) {
    try {
      const data = await readBookFile(item.path)
      tabs.openReader({ ...data, title: item.title || data.title }, false)
    } catch (error) {
      console.warn('[reader] 无法恢复阅读标签', item.path, error)
    }
  }
}

const gotLock = app.requestSingleInstanceLock()

if (!gotLock) {
  app.quit()
} else {
  app.on('second-instance', () => {
    if (controller) controller.reveal()
  })

  void app.whenReady().then(() => {
    initStore()
    installFanqieUserAgent()
    const config = getConfig()

    controller = new WindowController({
      onStateChange: () => broadcast(),
      onBoundsChange: (bounds: Rect) => updateConfig({ windowBounds: bounds }),
      getOpacity: () => getConfig().opacity,
      getAlwaysOnTop: () => getConfig().alwaysOnTop,
      getWindowBorder: () => getConfig().windowBorderEnabled
    })
    controller.create(config.windowBounds)

    const win = controller.getWindow()
    if (!win) return

    tabs = new TabManager(win, () => broadcast(), () => getConfig().theme)
    fanqieDownload = new FanqieDownloadService(tabs, () => broadcast())
    audio = new AudioController(tabs, () => broadcast())
    const restore = config.restoreTabsOnLaunch && config.tabs.length > 0
    const restoreReaders = config.restoreTabsOnLaunch ? config.readerTabs : []
    restoringReaderTabs = restoreReaders.length > 0
    tabs.init(restore ? config.tabs : [''])
    if (restoreReaders.length > 0) {
      void restoreReaderTabs(restoreReaders).finally(() => {
        restoringReaderTabs = false
        broadcast()
      })
    } else {
      restoringReaderTabs = false
    }

    watcher = new StealthWatcher({
      controller,
      isEnabled: () => getConfig().stealthEnabled,
      onTrigger: () => {
        tabs.pauseMedia()
        controller.vanish()
      }
    })
    watcher.start()

    registerIpc({
      controller,
      tabs,
      audio,
      fanqieDownload,
      buildState,
      onChange: () => broadcast()
    })

    createTray(() => controller.reveal())

    if (!app.isPackaged) {
      ;(globalThis as Record<string, unknown>).__moyuDebug = {
        controller,
        tabs,
        audio,
        fanqieDownload,
        watcher,
        screen,
        getConfig,
        isTrayCreated
      }
    }

    screen.on('display-metrics-changed', () => controller.refresh())
    let quitting = false
    app.on('before-quit', (event) => {
      if (quitting) return
      quitting = true
      event.preventDefault()
      void (async () => {
        await fanqieDownload.shutdown().catch(() => undefined)
        controller.allowQuit()
        watcher.stop()
        destroyTray()
        flushConfig()
        app.quit()
      })()
    })
  })

  app.on('window-all-closed', () => app.quit())
}

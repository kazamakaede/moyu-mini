import { app, screen } from 'electron'
import type { AppState, Rect } from '../shared/types'
import { IPC } from '../shared/ipc'
import { flushConfig, getConfig, initStore, updateConfig } from './store'
import { WindowController } from './windowController'
import { TabManager } from './tabManager'
import { AudioController } from './audioService'
import { StealthWatcher } from './stealthWatcher'
import { registerIpc } from './ipcHandlers'
import { createTray, destroyTray, isTrayCreated } from './tray'
import { installFanqieUserAgent } from './fanqieService'

let controller!: WindowController
let tabs!: TabManager
let audio!: AudioController
let watcher!: StealthWatcher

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
    tabs: tabs.list(),
    activeTabId: tabs.getActiveId(),
    canGoBack: tabs.canGoBack(),
    canGoForward: tabs.canGoForward()
  }
}

function broadcast(): void {
  const win = controller.getWindow()
  if (!win || win.isDestroyed()) return
  if (getConfig().restoreTabsOnLaunch) updateConfig({ tabs: tabs.getUrls() })
  const state = buildState()
  win.webContents.send(IPC.stateChanged, state)
  tabs.sendToSettings(IPC.stateChanged, state)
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
    audio = new AudioController(tabs, () => broadcast())
    const restore = config.restoreTabsOnLaunch && config.tabs.length > 0
    tabs.init(restore ? config.tabs : [''])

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
      buildState,
      onChange: () => broadcast()
    })

    createTray(() => controller.reveal())

    if (!app.isPackaged) {
      ;(globalThis as Record<string, unknown>).__moyuDebug = {
        controller,
        tabs,
        audio,
        watcher,
        screen,
        getConfig,
        isTrayCreated
      }
    }

    screen.on('display-metrics-changed', () => controller.refresh())
    app.on('before-quit', () => {
      controller.allowQuit()
      watcher.stop()
      destroyTray()
      flushConfig()
    })
  })

  app.on('window-all-closed', () => app.quit())
}

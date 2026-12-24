import { app, ipcMain, nativeTheme, screen } from 'electron'
import { join } from 'node:path'
import { pathToFileURL } from 'node:url'
import type { AppState, ReaderData, ReaderTabRef, Rect } from '../shared/types'
import { IPC } from '../shared/ipc'
import { flushConfig, getConfig, initStore, resolveTheme, updateConfig } from './store'
import { WindowController } from './windowController'
import { TabManager } from './tabManager'
import { AudioController } from './audioService'
import { FanqieDownloadService } from './fanqie/downloadService'
import { StealthWatcher } from './stealthWatcher'
import { registerIpc } from './ipcHandlers'
import { UpdateService } from './updateService'
import { SyncService } from './syncService'
import { createTray, destroyTray, isTrayCreated } from './tray'
import { installFanqieUserAgent } from './fanqieService'
import { readBookFile } from './readerService'
import { dipRectToPhysical } from './nativeWindow'

let controller!: WindowController
let tabs!: TabManager
let audio!: AudioController
let fanqieDownload!: FanqieDownloadService
let watcher!: StealthWatcher
let updates!: UpdateService
let syncService!: SyncService
let restoringReaderTabs = false
let tabsInitialized = false
const readerPreloadUrl = pathToFileURL(join(__dirname, '../preload/reader.js')).toString()

// 原型测试用：让 preview 构建可以和已安装版本同时运行，互不抢单实例锁。
if (process.env['MOYU_USER_DATA']) {
  app.setPath('userData', process.env['MOYU_USER_DATA'])
}

let resolveUiReady: (() => void) | null = null
ipcMain.on(IPC.appUiReady, () => resolveUiReady?.())

function waitForUiReady(): Promise<void> {
  return new Promise((resolve) => {
    let settled = false
    const finish = (): void => {
      if (settled) return
      settled = true
      clearTimeout(timer)
      if (resolveUiReady === finish) resolveUiReady = null
      resolve()
    }
    const timer = setTimeout(finish, 1500)
    resolveUiReady = finish
  })
}

function buildState(): AppState {
  const config = getConfig()
  return {
    mode: controller.getMode(),
    opacity: config.opacity,
    alwaysOnTop: config.alwaysOnTop,
    stealthEnabled: config.stealthEnabled,
    windowBorderEnabled: config.windowBorderEnabled,
    theme: config.theme,
    themeMode: config.themeMode,
    searchEngine: config.searchEngine,
    customSearchName: config.customSearchName,
    customSearchUrl: config.customSearchUrl,
    startPageUrl: config.startPageUrl,
    restoreTabsOnLaunch: config.restoreTabsOnLaunch,
    autoUpdate: config.autoUpdate,
    ...audio.getState(),
    fanqieDownload: fanqieDownload.getState(),
    fanqieDownloaderPath: config.fanqieDownloaderPath,
    fanqieSaveDir: config.fanqieSaveDir,
    fanqieFormat: config.fanqieFormat,
    tabs: tabs.list(),
    activeTabId: tabs.getActiveId(),
    canGoBack: tabs.canGoBack(),
    canGoForward: tabs.canGoForward(),
    settingsOpen: tabs.isSettingsOpen(),
    tutorialOpen: tabs.isTutorialOpen(),
    readerImmersive: tabs.isReaderImmersive(),
    sync: syncService.getState(),
    readerPreloadUrl,
    update: updates.getState()
  }
}

function broadcast(): void {
  const win = controller.getWindow()
  if (!win || win.isDestroyed()) return
  if (tabsInitialized && getConfig().restoreTabsOnLaunch && !restoringReaderTabs) {
    updateConfig({
      tabs: tabs.getUrls(),
      readerTabs: tabs.getReaderTabs(),
      activeTab: tabs.getActiveRef()
    })
  }
  const state = buildState()
  win.webContents.send(IPC.stateChanged, state)
}

function openTutorial(): void {
  if (tabs.isTutorialOpen()) return
  if (watcher) watcher.suspend()
  controller.setTutorialActive(true)
  tabs.showTutorial()
  controller.getWindow()?.webContents.focus()
}

function finishTutorial(): void {
  if (tabs.hideTutorial()) {
    if (watcher) watcher.resume()
    controller.setTutorialActive(false)
    const win = controller.getWindow()
    if (tabs.isSettingsOpen()) {
      win?.webContents.focus()
    } else {
      win?.focus()
      tabs.focusActive()
    }
  }
  updateConfig({ tutorialSeen: true })
  flushConfig()
}

function readerKind(path: string): 'text' | 'epub' {
  return /\.epub$/i.test(path) ? 'epub' : 'text'
}

function pendingReaderData(item: ReaderTabRef): ReaderData {
  return {
    path: item.path,
    bookId: '',
    title: item.title || '本地小说',
    kind: readerKind(item.path),
    chapters: [],
    bytes: new Uint8Array(),
    pending: true
  }
}

async function restoreReaderTabs(items: ReaderTabRef[], activePath?: string): Promise<void> {
  await syncService.syncBeforeOpen()
  const ordered = activePath
    ? [...items].sort((a, b) => (a.path === activePath ? -1 : b.path === activePath ? 1 : 0))
    : items
  for (const item of ordered) {
    try {
      const data = await readBookFile(item.path)
      const next = { ...data, title: item.title || data.title }
      if (!tabs.updateReaderData(item.path, next)) tabs.openReader(next, false)
    } catch (error) {
      console.warn('[reader] 无法恢复阅读标签', item.path, error)
      tabs.updateReaderData(item.path, {
        path: item.path,
        bookId: '',
        title: item.title || '本地小说',
        kind: readerKind(item.path),
        chapters: [{ title: '无法打开', html: '<p>文件缺失或解析失败。</p>' }],
        pending: false
      })
    }
  }
}

const gotLock = app.requestSingleInstanceLock()

if (!gotLock) {
  app.quit()
} else {
  app.on('second-instance', () => {
    if (!controller) return
    if (watcher) watcher.disarm()
    controller.reveal()
  })

  void app.whenReady().then(() => {
    initStore()
    installFanqieUserAgent()
    const config = getConfig()

    controller = new WindowController({
      onStateChange: () => broadcast(),
      onBoundsChange: (bounds: Rect) => updateConfig({ windowBoundsPhysical: bounds }),
      getOpacity: () => getConfig().opacity,
      getAlwaysOnTop: () => getConfig().alwaysOnTop,
      getWindowBorder: () => getConfig().windowBorderEnabled,
      getTheme: () => getConfig().theme
    })
    // 旧配置只有 DIP 尺寸，迁移一次；之后一律保存物理像素矩形。
    const savedPhysical =
      config.windowBoundsPhysical ??
      (config.windowBounds ? dipRectToPhysical(config.windowBounds) : null)
    const ready = controller.create(savedPhysical)

    const win = controller.getWindow()
    if (!win) return

    tabs = new TabManager(
      win,
      () => broadcast(),
      () => getConfig().theme
    )
    fanqieDownload = new FanqieDownloadService(tabs, () => broadcast())
    audio = new AudioController(tabs, () => broadcast())
    updates = new UpdateService(
      () => broadcast(),
      () => getConfig().autoUpdate
    )
    syncService = new SyncService(
      () => broadcast(),
      (bookId, record) => tabs.notifyReaderProgress(bookId, record)
    )
    let lastWakeSyncAt = 0
    const syncOnWake = (): void => {
      if (!getConfig().syncCode) return
      const now = Date.now()
      if (now - lastWakeSyncAt < 3000) return
      lastWakeSyncAt = now
      void syncService.syncNow()
    }
    win.on('focus', syncOnWake)
    win.on('show', syncOnWake)
    // 标签必须等窗口尺寸应用完再初始化：SetWindowPos 与 WebContentsView 的
    // 创建/加载同时发生会触发 Chromium 偶发原生崩溃。
    void ready.then(async () => {
      if (win.isDestroyed()) return
      if (!getConfig().tutorialSeen) openTutorial()
      const restore = config.restoreTabsOnLaunch
      const restoreReaders = restore ? config.readerTabs : []
      const savedActive = restore ? config.activeTab : null
      const activeReader =
        savedActive?.kind === 'reader'
          ? (restoreReaders.find((item) => item.path === savedActive.key) ?? null)
          : null

      restoringReaderTabs = restoreReaders.length > 0
      // 目标是阅读器时先不激活网页标签，避免启动时先闪一下网页。
      tabs.init(restore ? config.tabs : [], !activeReader)

      if (activeReader) {
        // 先用占位阅读标签把窗口显示出来，EPUB 解析完成后再填充内容。
        tabs.openReader(pendingReaderData(activeReader), true)
      } else {
        if (savedActive) tabs.activateRef(savedActive)
        if (tabs.list().length === 0) tabs.create('')
      }
      // 初始化完成前不要持久化标签，避免教程打开时的广播写入空列表。
      tabsInitialized = true

      // 先让宿主页面把 chrome/背板/教程覆盖层画出来，再让窗口可见。
      const uiReady = waitForUiReady()
      broadcast()
      await uiReady
      if (win.isDestroyed()) return
      controller.revealFromStartup()

      if (restoreReaders.length > 0) {
        void restoreReaderTabs(restoreReaders, activeReader?.path).finally(() => {
          restoringReaderTabs = false
          if (savedActive) tabs.activateRef(savedActive)
          if (tabs.list().length === 0) tabs.create('')
          broadcast()
        })
      } else {
        restoringReaderTabs = false
        if (tabs.list().length === 0) tabs.create('')
        broadcast()
      }
      updates.start()
      syncService.start()
    })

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
      onChange: () => broadcast(),
      openTutorial: () => openTutorial(),
      finishTutorial: () => finishTutorial(),
      updates,
      syncService
    })

    createTray(() => {
      watcher.disarm()
      controller.reveal()
    })

    if (!app.isPackaged) {
      ;(globalThis as Record<string, unknown>).__moyuDebug = {
        controller,
        tabs,
        audio,
        fanqieDownload,
        watcher,
        updates,
        screen,
        getConfig,
        isTrayCreated
      }
    }

    screen.on('display-metrics-changed', () => controller.refresh())
    nativeTheme.on('updated', () => {
      if (getConfig().themeMode !== 'system') return
      const theme = resolveTheme('system')
      updateConfig({ theme })
      tabs.applyTheme(theme)
      broadcast()
    })
    let quitting = false
    app.on('before-quit', (event) => {
      if (quitting) return
      quitting = true
      event.preventDefault()
      void (async () => {
        await fanqieDownload.shutdown().catch(() => undefined)
        controller.persistBounds()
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

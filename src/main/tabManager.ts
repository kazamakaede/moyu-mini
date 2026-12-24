import { BrowserWindow, webContents } from 'electron'
import type { WebContents } from 'electron'
import { join } from 'node:path'
import { pathToFileURL } from 'node:url'
import type {
  ActiveTabRef,
  ReaderData,
  ReaderProgress,
  ReaderTabRef,
  ReadingProgressRecord,
  TabInfo,
  TabKind,
  Theme
} from '../shared/types'
import { IPC } from '../shared/ipc'
import { BILIBILI_DESKTOP_WIDTH } from '../shared/constants'
import { PAUSE_MEDIA_SCRIPT } from './media'
import {
  FANQIE_FIT_SCRIPT,
  FANQIE_READER_FONT_SCRIPT,
  LIMESTART_FIT_SCRIPT,
  LOGIN_FIT_SCRIPT
} from './pageScripts'
import { fixFanqieUrl } from './fanqieService'
import { getConfig } from './store'
import { buildSearchUrl, classifyAddress } from '../shared/search'

interface TabRecord {
  id: number
  title: string
  url: string
  loading: boolean
  kind: TabKind
  wcId: number | null
  pendingUrl: string | null
}

export class TabManager {
  private tabs: TabRecord[] = []
  private activeId: number | null = null
  private nextId = 1
  private readonly readerData = new Map<number, ReaderData>()
  private readonly tabByWc = new Map<number, number>()
  private readonly shownTabs = new Set<number>()
  private audioMuted = true
  private settingsOpen = false
  private tutorialOpen = false
  private readerImmersive = false

  constructor(
    private readonly win: BrowserWindow,
    private readonly onChange: () => void,
    private readonly getTheme: () => Theme
  ) {
    this.win.on('resize', () => {
      for (const tab of this.tabs) this.applySiteZoom(tab)
    })
  }

  init(urls: string[], makeActive = true): void {
    for (const url of urls) this.create(url, false)
    if (makeActive) this.activate(this.tabs[0]?.id ?? null)
  }

  create(url = '', makeActive = true): number {
    const record: TabRecord = {
      id: this.nextId++,
      title: '新标签页',
      url,
      loading: false,
      kind: 'web',
      wcId: null,
      pendingUrl: null
    }
    this.tabs.push(record)
    if (makeActive) {
      this.resetImmersive()
      this.activeId = record.id
      this.settingsOpen = false
      this.markShown(record)
    }
    this.onChange()
    return record.id
  }

  /** 渲染层挂载 webview 后，把 guest 的 webContents id 报上来。 */
  attachView(tabId: number, wcId: number): void {
    const record = this.tabs.find((tab) => tab.id === tabId)
    if (!record) return
    // 同一个 guest 的重复上报（每次 dom-ready）直接忽略。
    if (record.wcId === wcId) return
    if (record.wcId !== null) {
      // 宿主页面重载后，旧 guest 可能还活着：替换映射并关闭旧 guest，
      // 否则新 guest 会被拒绝、标签停在空白。
      const previous = webContents.fromId(record.wcId)
      this.tabByWc.delete(record.wcId)
      record.wcId = null
      if (previous && !previous.isDestroyed()) {
        try {
          previous.close()
        } catch {
          /* 可能已销毁 */
        }
      }
    }
    const wc = webContents.fromId(wcId)
    if (!wc || wc.isDestroyed() || wc.hostWebContents !== this.win.webContents) return
    record.wcId = wcId
    this.tabByWc.set(wcId, tabId)
    const isCurrent = (): boolean => record.wcId === wcId
    wc.setAudioMuted(this.audioMuted)
    // 首次激活前不节流，保证隐藏/被覆盖时也能把首帧画出来；
    // 激活过的标签开启节流，切走或窗口隐藏到托盘时才不会一直跑。
    wc.setBackgroundThrottling(this.shownTabs.has(record.id))
    wc.setWindowOpenHandler(({ url }) => {
      if (/^https?:\/\//i.test(url)) this.create(url)
      return { action: 'deny' }
    })

    const handleNavigated = (target: string): void => {
      if (!isCurrent() || record.kind === 'reader') return
      const fixed = fixFanqieUrl(target)
      if (fixed !== target) {
        void wc.loadURL(fixed).catch(() => undefined)
        return
      }
      record.url = isStartPageUrl(target) ? '' : target
      this.applySiteZoom(record)
      this.onChange()
    }

    wc.on('page-title-updated', (_event, title) => {
      if (!isCurrent()) return
      record.title = title || (record.kind === 'reader' ? '本地小说' : '新标签页')
      this.onChange()
    })
    wc.on('did-start-loading', () => {
      if (!isCurrent()) return
      record.loading = true
      this.onChange()
    })
    wc.on('did-stop-loading', () => {
      if (!isCurrent()) return
      record.loading = false
      this.onChange()
    })
    wc.on('did-navigate', (_event, target) => handleNavigated(target))
    wc.on('did-navigate-in-page', (_event, target) => handleNavigated(target))
    wc.on('dom-ready', () => {
      if (!isCurrent()) return
      const current = wc.getURL()
      const themeScript = `document.documentElement.dataset.theme = ${JSON.stringify(this.getTheme())};`
      if (record.kind === 'reader' || isStartPageUrl(current)) {
        void wc.executeJavaScript(themeScript).catch(() => undefined)
        return
      }
      void wc.executeJavaScript(LOGIN_FIT_SCRIPT).catch(() => undefined)
      void wc.executeJavaScript(FANQIE_FIT_SCRIPT).catch(() => undefined)
      void wc.executeJavaScript(FANQIE_READER_FONT_SCRIPT).catch(() => undefined)
      void wc.executeJavaScript(LIMESTART_FIT_SCRIPT).catch(() => undefined)
    })
    wc.on('destroyed', () => {
      if (record.wcId !== wcId) return
      record.wcId = null
      this.tabByWc.delete(wcId)
      this.onChange()
    })

    if (record.kind === 'reader') {
      void wc
        .loadURL(`${rendererPageUrl('reader')}?theme=${this.getTheme()}`)
        .catch(() => undefined)
    } else if (record.pendingUrl) {
      const target = record.pendingUrl
      record.pendingUrl = null
      void wc.loadURL(target).catch(() => undefined)
    } else if (record.url) {
      void wc.loadURL(record.url).catch(() => undefined)
    } else {
      const config = getConfig()
      void wc
        .loadURL(config.startPageUrl || `${startPageUrl()}?theme=${this.getTheme()}`)
        .catch(() => undefined)
    }
    if (this.activeId === record.id && !this.settingsOpen && !this.tutorialOpen) {
      wc.focus()
    }
    this.onChange()
  }

  close(id: number): void {
    const index = this.tabs.findIndex((tab) => tab.id === id)
    if (index === -1) return
    const [record] = this.tabs.splice(index, 1)
    this.readerData.delete(record.id)
    this.shownTabs.delete(record.id)
    if (record.wcId !== null) {
      const wc = webContents.fromId(record.wcId)
      this.tabByWc.delete(record.wcId)
      record.wcId = null
      try {
        wc?.close()
      } catch {
        /* 可能已销毁 */
      }
    }
    if (this.activeId === id) {
      const next = this.tabs[Math.min(index, this.tabs.length - 1)]
      if (next) this.activate(next.id)
      else this.create('')
    } else {
      this.onChange()
    }
  }

  activate(id: number | null): void {
    if (id !== this.activeId) this.resetImmersive()
    this.activeId = id
    this.settingsOpen = false
    const record = this.activeRecord()
    if (record) {
      this.markShown(record)
      if (!this.tutorialOpen) this.tabContents(record)?.focus()
    }
    this.onChange()
  }

  showTutorial(): boolean {
    if (this.tutorialOpen) return false
    this.resetImmersive()
    this.tutorialOpen = true
    this.onChange()
    return true
  }

  hideTutorial(): boolean {
    if (!this.tutorialOpen) return false
    this.tutorialOpen = false
    this.onChange()
    return true
  }

  isTutorialOpen(): boolean {
    return this.tutorialOpen
  }

  openSettings(): number {
    if (!this.settingsOpen) this.resetImmersive()
    this.settingsOpen = !this.settingsOpen
    this.onChange()
    return this.activeId ?? 0
  }

  isSettingsOpen(): boolean {
    return this.settingsOpen
  }

  setReaderImmersive(wcId: number, enabled: boolean): void {
    const active = this.activeRecord()
    if (!active || active.kind !== 'reader') return
    if (this.settingsOpen || this.tutorialOpen) return
    if (wcId !== this.win.webContents.id && active.wcId !== wcId) return
    if (this.readerImmersive === enabled) return
    this.readerImmersive = enabled
    this.tabContents(active)?.send(IPC.readerImmersiveChanged, enabled)
    this.onChange()
  }

  isReaderImmersive(): boolean {
    return this.readerImmersive && this.activeRecord()?.kind === 'reader'
  }

  focusActive(): void {
    const active = this.activeRecord()
    if (active) this.tabContents(active)?.focus()
    if (!this.win.isDestroyed()) this.win.focus()
  }

  navigate(input: string): void {
    const active = this.activeRecord()
    if (!active) {
      this.create(input)
      return
    }
    if (active.kind !== 'web') return
    const url = this.normalizeUrl(input)
    active.url = url
    const wc = this.tabContents(active)
    if (wc) void wc.loadURL(url).catch(() => undefined)
    else active.pendingUrl = url
    this.onChange()
  }

  goBack(): void {
    const wc = this.activeContents()
    if (wc?.navigationHistory.canGoBack()) wc.navigationHistory.goBack()
  }

  goForward(): void {
    const wc = this.activeContents()
    if (wc?.navigationHistory.canGoForward()) wc.navigationHistory.goForward()
  }

  reload(): void {
    this.activeContents()?.reload()
  }

  canGoBack(): boolean {
    return this.activeContents()?.navigationHistory.canGoBack() ?? false
  }

  canGoForward(): boolean {
    return this.activeContents()?.navigationHistory.canGoForward() ?? false
  }

  pauseMedia(): void {
    for (const tab of this.tabs) {
      const wc = this.tabContents(tab)
      if (wc) void wc.executeJavaScript(PAUSE_MEDIA_SCRIPT).catch(() => undefined)
    }
  }

  setAudioMuted(muted: boolean): void {
    this.audioMuted = muted
    for (const tab of this.tabs) {
      const wc = this.tabContents(tab)
      if (wc) wc.setAudioMuted(muted)
    }
  }

  list(): TabInfo[] {
    return this.tabs.map((tab) => ({
      id: tab.id,
      title: tab.title,
      url: tab.url,
      loading: tab.loading,
      kind: tab.kind
    }))
  }

  openReader(data: ReaderData, makeActive = true): number {
    const record: TabRecord = {
      id: this.nextId++,
      title: data.title || '本地小说',
      url: data.path,
      loading: false,
      kind: 'reader',
      wcId: null,
      pendingUrl: null
    }
    this.readerData.set(record.id, data)
    this.tabs.push(record)
    if (makeActive) {
      this.resetImmersive()
      this.activeId = record.id
      this.settingsOpen = false
      this.markShown(record)
    }
    this.onChange()
    return record.id
  }

  getReaderDataByWebContents(webContentsId: number): ReaderData | null {
    const tabId = this.tabByWc.get(webContentsId)
    if (tabId === undefined) return null
    const record = this.tabs.find((tab) => tab.id === tabId)
    if (!record || record.kind !== 'reader') return null
    return this.readerData.get(record.id) ?? null
  }

  isReaderTab(id: number): boolean {
    return this.tabs.some((tab) => tab.id === id && tab.kind === 'reader')
  }

  notifyReaderProgress(bookId: string, record: ReadingProgressRecord): void {
    const progress: ReaderProgress = {
      chapter: record.chapter,
      ratio: record.ratio,
      chapterTitle: record.chapterTitle,
      totalChapters: record.totalChapters,
      title: record.title
    }
    for (const tab of this.tabs) {
      if (tab.kind !== 'reader') continue
      const data = this.readerData.get(tab.id)
      if (!data || data.bookId !== bookId) continue
      this.tabContents(tab)?.send(IPC.readerProgressChanged, bookId, progress)
    }
  }

  /** 占位阅读标签解析完成后更新数据并通知页面；标签不存在时返回 false。 */
  updateReaderData(path: string, data: ReaderData): boolean {
    const record = this.tabs.find((tab) => tab.kind === 'reader' && tab.url === path)
    if (!record) return false
    this.readerData.set(record.id, data)
    record.title = data.title || record.title
    this.tabContents(record)?.send(IPC.readerDataChanged)
    this.onChange()
    return true
  }

  getActiveWebTab(): { url: string; webContents: WebContents } | null {
    const record = this.activeRecord()
    if (!record || record.kind !== 'web') return null
    const wc = this.tabContents(record)
    if (!wc) return null
    return { url: record.url, webContents: wc }
  }

  getUrls(): string[] {
    return this.tabs
      .filter((tab) => tab.kind === 'web')
      .map((tab) => tab.url)
      .filter((url) => url.length > 0)
  }

  getReaderTabs(): ReaderTabRef[] {
    return this.tabs
      .filter((tab) => tab.kind === 'reader')
      .map((tab) => ({ path: tab.url, title: tab.title }))
  }

  getActiveRef(): ActiveTabRef | null {
    const record = this.activeRecord()
    if (!record || !record.url) return null
    if (record.kind === 'reader') return { kind: 'reader', key: record.url }
    if (record.kind === 'web') return { kind: 'web', key: record.url }
    return null
  }

  activateRef(ref: ActiveTabRef): boolean {
    const record = this.tabs.find((tab) =>
      ref.kind === 'reader'
        ? tab.kind === 'reader' && tab.url === ref.key
        : tab.kind === 'web' && tab.url === ref.key
    )
    if (!record) return false
    this.activate(record.id)
    return true
  }

  getActiveId(): number | null {
    return this.activeId
  }

  applyTheme(theme: Theme): void {
    const script = `document.documentElement.dataset.theme = ${JSON.stringify(theme)};`
    for (const tab of this.tabs) {
      const wc = this.tabContents(tab)
      if (!wc) continue
      if (tab.kind === 'reader' || isStartPageUrl(wc.getURL())) {
        void wc.executeJavaScript(script).catch(() => undefined)
      }
    }
  }

  private activeRecord(): TabRecord | null {
    return this.tabs.find((tab) => tab.id === this.activeId) ?? null
  }

  private resetImmersive(): void {
    if (!this.readerImmersive) return
    this.readerImmersive = false
    const active = this.activeRecord()
    if (active?.kind === 'reader') {
      this.tabContents(active)?.send(IPC.readerImmersiveChanged, false)
    }
  }

  /** 首次激活后开启后台节流；页面可见时 Chromium 不会降速。 */
  private markShown(record: TabRecord): void {
    if (this.shownTabs.has(record.id)) return
    this.shownTabs.add(record.id)
    this.tabContents(record)?.setBackgroundThrottling(true)
  }

  private activeContents(): WebContents | null {
    const active = this.activeRecord()
    return active ? this.tabContents(active) : null
  }

  private tabContents(record: TabRecord): WebContents | null {
    if (record.wcId === null) return null
    const wc = webContents.fromId(record.wcId)
    return wc && !wc.isDestroyed() ? wc : null
  }

  /** B 站桌面布局固定 1100px，按窗口内容宽度整体缩放以适配小窗 */
  private applySiteZoom(record: TabRecord): void {
    const wc = this.tabContents(record)
    if (!wc || this.win.isDestroyed()) return
    let isBilibili = false
    try {
      isBilibili = /(^|\.)bilibili\.com$/i.test(new URL(wc.getURL()).hostname)
    } catch {
      /* 空 URL 或本地页 */
    }
    if (!isBilibili) {
      if (Math.abs(wc.getZoomFactor() - 1) > 0.001) wc.setZoomFactor(1)
      return
    }
    const [width] = this.win.getContentSize()
    const factor = Math.min(1, Math.max(0.2, width / BILIBILI_DESKTOP_WIDTH))
    if (Math.abs(wc.getZoomFactor() - factor) > 0.001) wc.setZoomFactor(factor)
  }

  private normalizeUrl(input: string): string {
    const target = classifyAddress(input)
    if (target.kind === 'blank') return 'about:blank'
    if (target.kind === 'url') return target.url
    const config = getConfig()
    return buildSearchUrl(target.query, config.searchEngine, config.customSearchUrl)
  }
}

function rendererPageUrl(page: 'reader' | 'start'): string {
  const devUrl = process.env['ELECTRON_RENDERER_URL']
  if (devUrl) return `${devUrl}/${page}.html`
  return pathToFileURL(join(__dirname, `../renderer/${page}.html`)).toString()
}

function startPageUrl(): string {
  return rendererPageUrl('start')
}

function isStartPageUrl(url: string): boolean {
  return url.split('?')[0] === startPageUrl()
}

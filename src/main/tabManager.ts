import { BrowserWindow, WebContentsView } from 'electron'
import type { WebContents } from 'electron'
import { join } from 'node:path'
import { pathToFileURL } from 'node:url'
import type { ActiveTabRef, ReaderData, ReaderTabRef, TabInfo, TabKind, Theme } from '../shared/types'
import { IPC } from '../shared/ipc'
import {
  BILIBILI_DESKTOP_WIDTH,
  CHROME_HEIGHT,
  START_PAGE_BG_DARK,
  START_PAGE_BG_LIGHT
} from '../shared/constants'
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
  view: WebContentsView
  title: string
  url: string
  loading: boolean
  kind: TabKind
}

export class TabManager {
  private tabs: TabRecord[] = []
  private activeId: number | null = null
  private shownTabs = new Set<number>()
  private nextId = 1
  private readonly readerData = new Map<number, ReaderData>()
  private layoutRetry: ReturnType<typeof setTimeout> | null = null
  private moveLayoutTimer: ReturnType<typeof setTimeout> | null = null
  private layoutAttempts = 0
  private audioMuted = true
  private tutorialView: WebContentsView | null = null
  private tutorialFailTimer: ReturnType<typeof setTimeout> | null = null

  constructor(
    private readonly win: BrowserWindow,
    private readonly onChange: () => void,
    private readonly getTheme: () => Theme,
    private readonly onTutorialFailure: () => void = () => undefined
  ) {
    this.win.on('resize', () => {
      this.layout()
      for (const tab of this.tabs) this.applySiteZoom(tab)
    })
    this.win.on('show', () => this.layout())
    this.win.on('restore', () => this.layout())
    this.win.on('move', () => this.scheduleMoveLayout())
    this.win.on('closed', () => {
      this.tutorialView = null
      this.clearTutorialFailTimer()
    })
  }

  init(urls: string[], makeActive = true): void {
    for (const url of urls) this.create(url, false)
    if (makeActive) this.activate(this.tabs[0]?.id ?? null)
  }

  create(url = '', makeActive = true): number {
    const theme = this.getTheme()
    const config = getConfig()
    // 网页先用主题色打底；内置起始页页面透明，底色由 view 提供，避免首绘前闪底色
    const builtInStart = !url && !config.startPageUrl
    const view = new WebContentsView({
      webPreferences: { partition: 'persist:moyu', sandbox: true }
    })
    view.setBackgroundColor(
      builtInStart ? startPageBackground(theme) : theme === 'light' ? '#ffffff' : '#1c1c1e'
    )
    const record: TabRecord = {
      id: this.nextId++,
      view,
      title: '新标签页',
      url: '',
      loading: false,
      kind: 'web'
    }
    const webContents = view.webContents
    webContents.setAudioMuted(this.audioMuted)
    // 首次显示前不要节流：被覆盖的视图也要真正画出内容，切换时才不会先白一下。
    webContents.setBackgroundThrottling(false)
    webContents.setWindowOpenHandler(({ url }) => {
      if (/^https?:\/\//i.test(url)) this.create(url)
      return { action: 'deny' }
    })
    const handleNavigated = (target: string): void => {
      const fixed = fixFanqieUrl(target)
      if (fixed !== target) {
        void webContents.loadURL(fixed).catch(() => undefined)
        return
      }
      record.url = isStartPageUrl(target) ? '' : target
      this.applySiteZoom(record)
      this.onChange()
    }
    webContents.on('page-title-updated', (_event, title) => {
      record.title = title || '新标签页'
      this.onChange()
    })
    webContents.on('did-start-loading', () => {
      record.loading = true
      this.onChange()
    })
    webContents.on('did-stop-loading', () => {
      record.loading = false
      this.onChange()
    })
    webContents.on('did-navigate', (_event, target) => handleNavigated(target))
    webContents.on('did-navigate-in-page', (_event, target) => handleNavigated(target))
    webContents.on('dom-ready', () => {
      if (isStartPageUrl(webContents.getURL())) return
      void webContents.executeJavaScript(LOGIN_FIT_SCRIPT).catch(() => undefined)
      void webContents.executeJavaScript(FANQIE_FIT_SCRIPT).catch(() => undefined)
      void webContents.executeJavaScript(FANQIE_READER_FONT_SCRIPT).catch(() => undefined)
      void webContents.executeJavaScript(LIMESTART_FIT_SCRIPT).catch(() => undefined)
    })
    this.tabs.push(record)
    // 所有标签视图从创建起就挂在窗口最底层，激活时再移到最上层。
    // 一直被合成器持有的话，首次切换不需要重新建立合成面，不会闪白。
    this.layout()
    if (this.win && !this.win.isDestroyed()) this.win.contentView.addChildView(view, 0)
    if (url) this.navigateUrl(record, url)
    else {
      void webContents
        .loadURL(config.startPageUrl || `${startPageUrl()}?theme=${theme}`)
        .catch(() => undefined)
    }
    if (makeActive) this.activate(record.id)
    this.onChange()
    return record.id
  }

  close(id: number): void {
    const index = this.tabs.findIndex((tab) => tab.id === id)
    if (index === -1) return
    const [record] = this.tabs.splice(index, 1)
    this.readerData.delete(record.id)
    if (this.win && !this.win.isDestroyed()) {
      try {
        this.win.contentView.removeChildView(record.view)
      } catch {
        /* 未挂载 */
      }
    }
    try {
      record.view.webContents.close()
    } catch {
      /* 可能已销毁 */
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
    this.activeId = id
    this.attachActive()
    this.onChange()
  }

  /** 全窗教程覆盖层：不进入 tabs 列表，关闭时恢复原活动标签。 */
  showTutorial(): boolean {
    if (!this.win || this.win.isDestroyed()) return false
    if (this.tutorialView) {
      this.win.contentView.addChildView(this.tutorialView)
      this.tutorialView.webContents.focus()
      return false
    }
    const view = new WebContentsView({
      webPreferences: {
        preload: join(__dirname, '../preload/tutorial.js'),
        sandbox: false
      }
    })
    view.setBackgroundColor(this.getTheme() === 'light' ? '#f7f8fa' : '#10141c')
    const webContents = view.webContents
    webContents.setBackgroundThrottling(false)
    webContents.setWindowOpenHandler(() => ({ action: 'deny' }))
    webContents.on('did-fail-load', (_event, code, _description, _url, isMainFrame) => {
      // about:blank 被后续 loadURL 打断时会报 ERR_ABORTED，不能当成加载失败。
      if (isMainFrame && code !== -3) this.failTutorial()
    })
    // 新视图会先加载 about:blank，不能直接用 once('did-finish-load') 清计时器。
    const clearOnTutorialLoad = (): void => {
      if (!webContents.getURL().includes('/tutorial.html')) return
      this.clearTutorialFailTimer()
      webContents.focus()
    }
    webContents.on('dom-ready', clearOnTutorialLoad)
    webContents.on('did-finish-load', clearOnTutorialLoad)
    this.tutorialView = view
    this.tutorialFailTimer = setTimeout(() => this.failTutorial(), 15000)
    this.win.contentView.addChildView(view)
    this.layout()
    void webContents
      .loadURL(`${rendererPageUrl('tutorial')}?theme=${this.getTheme()}`)
      .catch(() => this.failTutorial())
    webContents.focus()
    return true
  }

  hideTutorial(): boolean {
    const view = this.tutorialView
    if (!view) return false
    this.tutorialView = null
    this.clearTutorialFailTimer()
    if (this.win && !this.win.isDestroyed()) {
      try {
        this.win.contentView.removeChildView(view)
      } catch {
        /* 未挂载 */
      }
    }
    try {
      view.webContents.close()
    } catch {
      /* 可能已销毁 */
    }
    this.attachActive()
    return true
  }

  isTutorialOpen(): boolean {
    return this.tutorialView !== null
  }

  focusActive(): void {
    if (!this.win || this.win.isDestroyed()) return
    this.activeRecord()?.view.webContents.focus()
    this.win.focus()
  }

  private failTutorial(): void {
    if (!this.tutorialView) return
    this.onTutorialFailure()
  }

  private clearTutorialFailTimer(): void {
    if (this.tutorialFailTimer) clearTimeout(this.tutorialFailTimer)
    this.tutorialFailTimer = null
  }

  navigate(input: string): void {
    const active = this.activeRecord()
    if (!active) {
      this.create(input)
      return
    }
    if (active.kind !== 'web') return
    this.navigateUrl(active, input)
  }

  goBack(): void {
    const history = this.activeRecord()?.view.webContents.navigationHistory
    if (history?.canGoBack()) history.goBack()
  }

  goForward(): void {
    const history = this.activeRecord()?.view.webContents.navigationHistory
    if (history?.canGoForward()) history.goForward()
  }

  reload(): void {
    const webContents = this.activeRecord()?.view.webContents
    if (webContents) webContents.reload()
  }

  canGoBack(): boolean {
    return this.activeRecord()?.view.webContents.navigationHistory.canGoBack() ?? false
  }

  canGoForward(): boolean {
    return this.activeRecord()?.view.webContents.navigationHistory.canGoForward() ?? false
  }

  pauseMedia(): void {
    for (const tab of this.tabs) {
      void tab.view.webContents.executeJavaScript(PAUSE_MEDIA_SCRIPT).catch(() => undefined)
    }
  }

  setAudioMuted(muted: boolean): void {
    this.audioMuted = muted
    for (const tab of this.tabs) {
      if (tab.kind === 'web' && !tab.view.webContents.isDestroyed()) {
        tab.view.webContents.setAudioMuted(muted)
      }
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
    const view = new WebContentsView({
      webPreferences: {
        preload: join(__dirname, '../preload/reader.js'),
        sandbox: false
      }
    })
    view.setBackgroundColor(this.getTheme() === 'light' ? '#ffffff' : '#1c1c1e')
    const record: TabRecord = {
      id: this.nextId++,
      view,
      title: data.title || '本地小说',
      url: data.path,
      loading: false,
      kind: 'reader'
    }
    this.readerData.set(record.id, data)
    const webContents = view.webContents
    webContents.setBackgroundThrottling(false)
    webContents.on('page-title-updated', (_event, nextTitle) => {
      record.title = nextTitle || data.title
      this.onChange()
    })
    webContents.on('did-start-loading', () => {
      record.loading = true
      this.onChange()
    })
    webContents.on('did-stop-loading', () => {
      record.loading = false
      this.onChange()
    })
    this.tabs.push(record)
    this.layout()
    if (this.win && !this.win.isDestroyed()) this.win.contentView.addChildView(view, 0)
    void webContents
      .loadURL(`${rendererPageUrl('reader')}?theme=${this.getTheme()}`)
      .catch(() => undefined)
    if (makeActive) this.activate(record.id)
    this.onChange()
    return record.id
  }

  openSettings(): number {
    const existing = this.tabs.find((tab) => tab.kind === 'settings')
    if (existing) {
      this.activate(existing.id)
      return existing.id
    }
    const view = new WebContentsView({
      webPreferences: {
        preload: join(__dirname, '../preload/index.js'),
        sandbox: false
      }
    })
    // 设置页是不透明的应用内页面：view 先铺主题底色，避免页面首帧绘制前闪透明
    view.setBackgroundColor(this.getTheme() === 'light' ? '#f7f8fa' : '#10141c')
    const record: TabRecord = {
      id: this.nextId++,
      view,
      title: '设置',
      url: '',
      loading: false,
      kind: 'settings'
    }
    const webContents = view.webContents
    webContents.setBackgroundThrottling(false)
    webContents.on('page-title-updated', (_event, title) => {
      record.title = title || '设置'
      this.onChange()
    })
    webContents.on('did-start-loading', () => {
      record.loading = true
      this.onChange()
    })
    webContents.on('did-stop-loading', () => {
      record.loading = false
      this.onChange()
    })
    this.tabs.push(record)
    this.layout()
    if (this.win && !this.win.isDestroyed()) this.win.contentView.addChildView(view, 0)
    void webContents
      .loadURL(`${rendererPageUrl('settings')}?theme=${this.getTheme()}`)
      .catch(() => undefined)
    this.activate(record.id)
    this.onChange()
    return record.id
  }

  getReaderDataByWebContents(webContentsId: number): ReaderData | null {
    const record = this.tabs.find(
      (tab) => tab.kind === 'reader' && tab.view.webContents.id === webContentsId
    )
    if (!record) return null
    return this.readerData.get(record.id) ?? null
  }

  /** 占位阅读标签解析完成后更新数据并通知页面；标签不存在时返回 false。 */
  updateReaderData(path: string, data: ReaderData): boolean {
    const record = this.tabs.find((tab) => tab.kind === 'reader' && tab.url === path)
    if (!record) return false
    this.readerData.set(record.id, data)
    record.title = data.title || record.title
    if (!record.view.webContents.isDestroyed()) {
      record.view.webContents.send(IPC.readerDataChanged)
    }
    this.onChange()
    return true
  }

  getActiveWebTab(): { url: string; webContents: WebContents } | null {
    const record = this.activeRecord()
    if (!record || record.kind !== 'web') return null
    return { url: record.url, webContents: record.view.webContents }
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

  sendToSettings(channel: string, payload: unknown): void {
    for (const tab of this.tabs) {
      if (tab.kind === 'settings') tab.view.webContents.send(channel, payload)
    }
  }

  getActiveId(): number | null {
    return this.activeId
  }

  applyTheme(theme: Theme): void {
    if (!this.win || this.win.isDestroyed()) return
    const script = `document.documentElement.dataset.theme = ${JSON.stringify(theme)};`
    for (const tab of this.tabs) {
      const isBuiltInStart =
        tab.kind === 'web' && isStartPageUrl(tab.view.webContents.getURL())
      if (isBuiltInStart) tab.view.setBackgroundColor(startPageBackground(theme))
      const applies = tab.kind === 'reader' || tab.kind === 'settings' || isBuiltInStart
      if (applies) {
        void tab.view.webContents.executeJavaScript(script).catch(() => undefined)
      }
    }
    if (this.tutorialView) {
      void this.tutorialView.webContents.executeJavaScript(script).catch(() => undefined)
    }
  }

  private activeRecord(): TabRecord | null {
    return this.tabs.find((tab) => tab.id === this.activeId) ?? null
  }

  private attachActive(): void {
    if (!this.win || this.win.isDestroyed()) return
    const active = this.activeRecord()
    if (!active) return
    // 视图从创建起就挂在窗口里；切换只把它移到最上层，不摘挂其它视图，
    // 这样每个标签的合成面一直存在，首次切换也不会闪白。
    this.win.contentView.addChildView(active.view)
    if (!this.shownTabs.has(active.id)) {
      this.shownTabs.add(active.id)
      try {
        active.view.webContents.setBackgroundThrottling(true)
      } catch {
        /* 页面已销毁 */
      }
    }
    if (this.tutorialView) this.win.contentView.addChildView(this.tutorialView)
    this.layout()
  }

  private layout(): void {
    if (!this.win || this.win.isDestroyed()) return
    const [width, height] = this.win.getContentSize()
    if (width <= 0 || height <= CHROME_HEIGHT) {
      this.scheduleLayoutRetry()
      return
    }
    this.layoutAttempts = 0
    const bounds = {
      x: 0,
      y: CHROME_HEIGHT,
      width,
      height: Math.max(0, height - CHROME_HEIGHT)
    }
    // 所有视图保持同一尺寸，隐藏/被覆盖的标签也在后台按最终尺寸绘制。
    for (const tab of this.tabs) tab.view.setBounds(bounds)
    if (this.tutorialView) {
      this.tutorialView.setBounds({ x: 0, y: 0, width, height })
    }
  }

  /** 跨显示器移动后 DPI 可能变化，停下再把活动视图按新窗口重设一次 */
  private scheduleMoveLayout(): void {
    if (this.moveLayoutTimer) clearTimeout(this.moveLayoutTimer)
    this.moveLayoutTimer = setTimeout(() => {
      this.moveLayoutTimer = null
      this.layout()
    }, 120)
  }

  /** B 站桌面布局固定 1100px，按窗口内容宽度整体缩放以适配小窗 */
  private applySiteZoom(record: TabRecord): void {
    const wc = record.view.webContents
    if (wc.isDestroyed() || !this.win || this.win.isDestroyed()) return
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

  private scheduleLayoutRetry(): void {
    if (this.layoutRetry || this.layoutAttempts >= 40) return
    this.layoutAttempts += 1
    this.layoutRetry = setTimeout(() => {
      this.layoutRetry = null
      this.layout()
    }, 100)
  }

  private navigateUrl(record: TabRecord, input: string): void {
    const url = this.normalizeUrl(input)
    void record.view.webContents.loadURL(url).catch(() => undefined)
  }

  private normalizeUrl(input: string): string {
    const target = classifyAddress(input)
    if (target.kind === 'blank') return 'about:blank'
    if (target.kind === 'url') return target.url
    const config = getConfig()
    return buildSearchUrl(target.query, config.searchEngine, config.customSearchUrl)
  }
}

function rendererPageUrl(page: 'index' | 'reader' | 'start' | 'settings' | 'tutorial'): string {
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

function startPageBackground(theme: Theme): string {
  return theme === 'light' ? START_PAGE_BG_LIGHT : START_PAGE_BG_DARK
}

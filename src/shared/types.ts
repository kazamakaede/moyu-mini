export type WindowMode = 'expanded' | 'vanished'

export type TabKind = 'web' | 'reader'

export type Theme = 'dark' | 'light'

export type ThemeMode = Theme | 'system'

export type SearchEngine = 'bing' | 'google' | 'custom'

export interface Rect {
  x: number
  y: number
  width: number
  height: number
}

export interface TabInfo {
  id: number
  title: string
  url: string
  loading: boolean
  kind: TabKind
}

export interface AudioOutput {
  id: string
  label: string
}

export interface ReaderProgress {
  chapter: number
  ratio: number
  chapterTitle?: string
  totalChapters?: number
  title?: string
}

export interface ReadingProgressRecord {
  bookId: string
  title: string
  chapter: number
  chapterTitle: string
  ratio: number
  totalChapters: number
  updatedAt: number
  deviceId: string
  deviceName: string
}

export type SyncStatus = 'idle' | 'syncing' | 'ok' | 'error'

export interface SyncState {
  configured: boolean
  serverUrl: string
  deviceName: string
  status: SyncStatus
  message: string
  lastSyncAt: number | null
}

export interface SyncActionResult {
  ok: boolean
  message: string
  syncCode?: string
}

export interface ReaderState {
  fontSize: number
  lineHeight: number
  progress: ReaderProgress | null
}

export interface ReaderChapter {
  title: string
  html: string
}

export interface ReaderTabRef {
  path: string
  title: string
}

export interface ActiveTabRef {
  kind: 'web' | 'reader'
  key: string
}

export interface ReaderData {
  path: string
  bookId: string
  title: string
  author?: string
  kind: 'text' | 'epub'
  bytes?: Uint8Array
  chapters?: ReaderChapter[]
  /** 阅读标签已创建但文件仍在解析，页面先显示加载状态。 */
  pending?: boolean
}

export type FanqieFormat = 'txt' | 'epub' | 'both'

export type FanqieDownloadPhase =
  | 'idle'
  | 'resolving'
  | 'ready'
  | 'downloading'
  | 'parsing'
  | 'done'
  | 'error'

export interface FanqieDownloadState {
  phase: FanqieDownloadPhase
  bookId: string
  title: string
  author: string
  format: FanqieFormat
  progress: number
  message: string
  error: string
}

export interface ReaderApi {
  getData(): Promise<ReaderData | null>
  getState(bookId: string, fallbackPath?: string): Promise<ReaderState>
  saveProgress(bookId: string, progress: ReaderProgress): Promise<void>
  setTypography(fontSize: number, lineHeight: number): Promise<void>
  setImmersive(immersive: boolean): Promise<void>
  onDataChanged(callback: () => void): () => void
  onProgressChanged(callback: (bookId: string, progress: ReaderProgress) => void): () => void
  onImmersiveChanged(callback: (immersive: boolean) => void): () => void
}

export interface TutorialApi {
  finish(): void
}

export type UpdateStatus =
  | 'idle'
  | 'checking'
  | 'available'
  | 'downloading'
  | 'downloaded'
  | 'up-to-date'
  | 'error'

export type UpdateSource = 'github' | 'cos' | 'custom'

export interface UpdateState {
  status: UpdateStatus
  currentVersion: string
  latestVersion: string
  progress: number
  error: string
  portable: boolean
  supported: boolean
  checkedAt: number | null
  source: UpdateSource | ''
}

export interface AppState {
  mode: WindowMode
  opacity: number
  alwaysOnTop: boolean
  stealthEnabled: boolean
  windowBorderEnabled: boolean
  theme: Theme
  themeMode: ThemeMode
  searchEngine: SearchEngine
  customSearchName: string
  customSearchUrl: string
  startPageUrl: string
  restoreTabsOnLaunch: boolean
  autoUpdate: boolean
  audioAllowed: boolean
  audioMuted: boolean
  audioOutputLabel: string
  audioSafeDeviceLabel: string
  audioOutputs: AudioOutput[]
  fanqieDownload: FanqieDownloadState
  fanqieDownloaderPath: string
  fanqieSaveDir: string
  fanqieFormat: FanqieFormat
  tabs: TabInfo[]
  activeTabId: number | null
  canGoBack: boolean
  canGoForward: boolean
  settingsOpen: boolean
  tutorialOpen: boolean
  readerImmersive: boolean
  sync: SyncState
  readerPreloadUrl: string
  update: UpdateState
}

export interface AppConfig {
  windowBounds: Rect | null
  windowBoundsPhysical: Rect | null
  opacity: number
  alwaysOnTop: boolean
  stealthEnabled: boolean
  windowBorderEnabled: boolean
  theme: Theme
  themeMode: ThemeMode
  searchEngine: SearchEngine
  customSearchName: string
  customSearchUrl: string
  startPageUrl: string
  restoreTabsOnLaunch: boolean
  tutorialSeen: boolean
  autoUpdate: boolean
  audioSafeDeviceLabel: string
  fanqieDownloaderPath: string
  fanqieSaveDir: string
  fanqieFormat: FanqieFormat
  tabs: string[]
  readerTabs: ReaderTabRef[]
  activeTab: ActiveTabRef | null
  readerFontSize: number
  readerLineHeight: number
  readerProgress: Record<string, ReaderProgress>
  readerTitles: Record<string, string>
  readerBookProgress: Record<string, ReadingProgressRecord>
  syncServerUrl: string
  syncCode: string
  deviceId: string
  deviceName: string
  lastSyncRevision: number
  syncLastSyncAt: number | null
  syncPendingBookIds: string[]
}

export interface RendererApi {
  getState(): Promise<AppState>
  onStateChanged(callback: (state: AppState) => void): () => void
  navigate(url: string): Promise<void>
  back(): Promise<void>
  forward(): Promise<void>
  reload(): Promise<void>
  newTab(): Promise<void>
  closeTab(id: number): Promise<void>
  activateTab(id: number): Promise<void>
  setOpacity(value: number): Promise<void>
  setAlwaysOnTop(value: boolean): Promise<void>
  setStealthEnabled(value: boolean): Promise<void>
  setTheme(value: ThemeMode): Promise<void>
  openLocalFile(path?: string): Promise<boolean>
  openFanqie(): Promise<void>
  openBilibili(): Promise<void>
  openSettings(): Promise<void>
  openTutorial(): Promise<void>
  setReaderImmersive(value: boolean): Promise<void>
  checkForUpdates(): Promise<void>
  downloadUpdate(): Promise<void>
  installUpdate(): void
  setAutoUpdate(value: boolean): Promise<void>
  openUpdatePage(): Promise<void>
  setSearchEngine(engine: SearchEngine, name: string, url: string): Promise<void>
  setStartPage(url: string): Promise<void>
  setRestoreTabsOnLaunch(value: boolean): Promise<void>
  reportAudioOutput(defaultLabel: string, outputs: AudioOutput[]): void
  setAudioMuted(value: boolean): Promise<void>
  setAudioSafeDevice(label: string): Promise<void>
  fanqieResolve(): Promise<void>
  fanqieStart(format: FanqieFormat): Promise<void>
  fanqieCancel(): Promise<void>
  fanqiePickDownloader(): Promise<boolean>
  fanqiePickSaveDir(): Promise<boolean>
  fanqieProbe(): Promise<{ ok: boolean; message: string }>
  setFanqieFormat(format: FanqieFormat): Promise<void>
  fanqieShowError(): Promise<void>
  setWindowBorder(value: boolean): Promise<void>
  startWindowDrag(): void
  endWindowDrag(): void
  closeWindow(): Promise<void>
  registerTabView(tabId: number, webContentsId: number): void
  uiReady(): void
  setSyncSettings(
    serverUrl: string,
    deviceName: string,
    syncCode?: string
  ): Promise<SyncActionResult>
  createSyncSpace(serverUrl: string): Promise<SyncActionResult>
  getSyncCode(): Promise<string>
  syncNow(): Promise<SyncActionResult>
}

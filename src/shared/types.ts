export type WindowMode = 'expanded' | 'vanished'

export type TabKind = 'web' | 'reader' | 'settings'

export type Theme = 'dark' | 'light'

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
}

export interface ReaderState {
  fontSize: number
  lineHeight: number
  progress: ReaderProgress | null
}

export interface ReaderData {
  path: string
  title: string
  bytes: Uint8Array
}

export interface ReaderApi {
  getData(): Promise<ReaderData | null>
  getState(path: string): Promise<ReaderState>
  saveProgress(path: string, progress: ReaderProgress): Promise<void>
  setTypography(fontSize: number, lineHeight: number): Promise<void>
}

export interface AppState {
  mode: WindowMode
  opacity: number
  alwaysOnTop: boolean
  stealthEnabled: boolean
  windowBorderEnabled: boolean
  theme: Theme
  searchEngine: SearchEngine
  customSearchName: string
  customSearchUrl: string
  startPageUrl: string
  restoreTabsOnLaunch: boolean
  audioAllowed: boolean
  audioMuted: boolean
  audioOutputLabel: string
  audioSafeDeviceLabel: string
  audioOutputs: AudioOutput[]
  tabs: TabInfo[]
  activeTabId: number | null
  canGoBack: boolean
  canGoForward: boolean
}

export interface AppConfig {
  windowBounds: Rect | null
  opacity: number
  alwaysOnTop: boolean
  stealthEnabled: boolean
  windowBorderEnabled: boolean
  theme: Theme
  searchEngine: SearchEngine
  customSearchName: string
  customSearchUrl: string
  startPageUrl: string
  restoreTabsOnLaunch: boolean
  audioSafeDeviceLabel: string
  tabs: string[]
  readerFontSize: number
  readerLineHeight: number
  readerProgress: Record<string, ReaderProgress>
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
  setTheme(value: Theme): Promise<void>
  openLocalFile(path?: string): Promise<boolean>
  openFanqie(): Promise<void>
  openBilibili(): Promise<void>
  openSettings(): Promise<void>
  setSearchEngine(engine: SearchEngine, name: string, url: string): Promise<void>
  setStartPage(url: string): Promise<void>
  setRestoreTabsOnLaunch(value: boolean): Promise<void>
  reportAudioOutput(defaultLabel: string, outputs: AudioOutput[]): void
  setAudioMuted(value: boolean): Promise<void>
  setAudioSafeDevice(label: string): Promise<void>
  setWindowBorder(value: boolean): Promise<void>
  startWindowDrag(): void
  endWindowDrag(): void
  minimize(): Promise<void>
  closeWindow(): Promise<void>
}

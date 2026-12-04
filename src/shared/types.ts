export type WindowMode = 'expanded' | 'vanished'

export type TabKind = 'web' | 'reader'

export type Theme = 'dark' | 'light'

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
  theme: Theme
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
  theme: Theme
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
  startWindowDrag(): void
  endWindowDrag(): void
  minimize(): Promise<void>
  closeWindow(): Promise<void>
}

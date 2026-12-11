import { app, nativeTheme } from 'electron'
import { existsSync, readFileSync, renameSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import type {
  ActiveTabRef,
  AppConfig,
  FanqieFormat,
  ReaderProgress,
  ReaderTabRef,
  Rect,
  SearchEngine,
  Theme,
  ThemeMode
} from '../shared/types'
import { isValidSearchTemplate, isValidStartPageUrl } from '../shared/search'
import { normalizeAudioLabel } from '../shared/audio'
import {
  OPACITY_MAX,
  OPACITY_MIN,
  READER_FONT_MAX,
  READER_FONT_MIN,
  READER_LINE_MAX,
  READER_LINE_MIN
} from '../shared/constants'

const DEFAULT_CONFIG: AppConfig = {
  windowBounds: null,
  windowBoundsPhysical: null,
  opacity: 1,
  alwaysOnTop: true,
  stealthEnabled: false,
  windowBorderEnabled: false,
  theme: 'light',
  themeMode: 'light',
  searchEngine: 'bing',
  customSearchName: '',
  customSearchUrl: '',
  startPageUrl: '',
  restoreTabsOnLaunch: true,
  tutorialSeen: false,
  autoUpdate: false,
  audioSafeDeviceLabel: '',
  fanqieDownloaderPath: '',
  fanqieSaveDir: '',
  fanqieFormat: 'epub',
  tabs: [],
  readerTabs: [],
  activeTab: null,
  readerFontSize: 18,
  readerLineHeight: 1.8,
  readerProgress: {},
  readerTitles: {}
}

let config: AppConfig = { ...DEFAULT_CONFIG }
let configPath = ''
let saveTimer: NodeJS.Timeout | null = null

function clamp(value: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, value))
}

function sanitizeBounds(value: unknown): Rect | null {
  if (!value || typeof value !== 'object') return null
  const raw = value as Record<string, unknown>
  const numbers = ['x', 'y', 'width', 'height'].map((key) => Number(raw[key]))
  if (numbers.some((n) => !Number.isFinite(n))) return null
  const [x, y, width, height] = numbers
  if (width < 100 || height < 100) return null
  return { x, y, width, height }
}

function sanitizeProgress(value: unknown): Record<string, ReaderProgress> {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return {}
  const out: Record<string, ReaderProgress> = {}
  for (const [key, raw] of Object.entries(value as Record<string, unknown>).slice(0, 200)) {
    if (!raw || typeof raw !== 'object') continue
    const data = raw as { chapter?: unknown; ratio?: unknown }
    const chapter = Number(data.chapter)
    const ratio = Number(data.ratio)
    if (!Number.isFinite(chapter) || chapter < 0) continue
    out[key] = {
      chapter: Math.floor(chapter),
      ratio: Number.isFinite(ratio) ? Math.min(1, Math.max(0, ratio)) : 0
    }
  }
  return out
}

function sanitizeReaderTitles(value: unknown): Record<string, string> {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return {}
  const out: Record<string, string> = {}
  for (const [key, raw] of Object.entries(value as Record<string, unknown>).slice(0, 300)) {
    if (typeof raw !== 'string') continue
    const title = raw.trim().slice(0, 200)
    if (!key || !title) continue
    out[key.slice(0, 2048)] = title
  }
  return out
}

function sanitizeReaderTabs(value: unknown): ReaderTabRef[] {
  if (!Array.isArray(value)) return []
  const out: ReaderTabRef[] = []
  for (const item of value.slice(0, 20)) {
    if (!item || typeof item !== 'object') continue
    const raw = item as { path?: unknown; title?: unknown }
    const path = typeof raw.path === 'string' ? raw.path.trim().slice(0, 2048) : ''
    if (!path) continue
    const title = typeof raw.title === 'string' ? raw.title.trim().slice(0, 200) : ''
    out.push({ path, title })
  }
  return out
}

function sanitizeActiveTab(value: unknown): ActiveTabRef | null {
  if (!value || typeof value !== 'object') return null
  const raw = value as { kind?: unknown; key?: unknown }
  const kind = raw.kind === 'reader' ? 'reader' : raw.kind === 'web' ? 'web' : null
  const key = typeof raw.key === 'string' ? raw.key.trim().slice(0, 2048) : ''
  return kind && key ? { kind, key } : null
}

export function sanitizeSearchEngine(value: unknown): SearchEngine {
  return value === 'google' || value === 'custom' ? value : 'bing'
}

export function sanitizeCustomSearchName(value: unknown): string {
  return typeof value === 'string' ? value.trim().slice(0, 40) : ''
}

export function sanitizeCustomSearchUrl(value: unknown): string {
  if (typeof value !== 'string') return ''
  const text = value.trim().slice(0, 2048)
  return isValidSearchTemplate(text) ? text : ''
}

export function sanitizeStartPageUrl(value: unknown): string {
  if (typeof value !== 'string') return ''
  const text = value.trim().slice(0, 2048)
  return text && isValidStartPageUrl(text) ? text : ''
}

export function sanitizePath(value: unknown): string {
  return typeof value === 'string' ? value.trim().slice(0, 2048) : ''
}

export function sanitizeFanqieFormat(value: unknown): FanqieFormat {
  return value === 'txt' || value === 'both' ? value : 'epub'
}

function sanitizeThemeMode(value: unknown, theme: Theme): ThemeMode {
  if (value === 'system' || value === 'light' || value === 'dark') return value
  return theme
}

export function resolveTheme(mode: ThemeMode): Theme {
  if (mode === 'system') return nativeTheme.shouldUseDarkColors ? 'dark' : 'light'
  return mode
}

function sanitize(raw: unknown): AppConfig {
  const data = (raw && typeof raw === 'object' ? raw : {}) as Partial<AppConfig>
  const opacity = Number(data.opacity)
  const fontSize = Number(data.readerFontSize)
  const lineHeight = Number(data.readerLineHeight)
  const theme: Theme = data.theme === 'dark' ? 'dark' : 'light'
  return {
    windowBounds: sanitizeBounds(data.windowBounds),
    windowBoundsPhysical: sanitizeBounds(data.windowBoundsPhysical),
    opacity: Number.isFinite(opacity) ? clamp(opacity, OPACITY_MIN, OPACITY_MAX) : 1,
    alwaysOnTop: data.alwaysOnTop === true,
    stealthEnabled: data.stealthEnabled === true,
    windowBorderEnabled: data.windowBorderEnabled === true,
    theme,
    themeMode: sanitizeThemeMode(data.themeMode, theme),
    searchEngine: sanitizeSearchEngine(data.searchEngine),
    customSearchName: sanitizeCustomSearchName(data.customSearchName),
    customSearchUrl: sanitizeCustomSearchUrl(data.customSearchUrl),
    startPageUrl: sanitizeStartPageUrl(data.startPageUrl),
    restoreTabsOnLaunch: data.restoreTabsOnLaunch !== false,
    tutorialSeen: data.tutorialSeen === true,
    autoUpdate: data.autoUpdate === true,
    audioSafeDeviceLabel:
      typeof data.audioSafeDeviceLabel === 'string'
        ? normalizeAudioLabel(data.audioSafeDeviceLabel).slice(0, 200)
        : '',
    fanqieDownloaderPath: sanitizePath(data.fanqieDownloaderPath),
    fanqieSaveDir: sanitizePath(data.fanqieSaveDir),
    fanqieFormat: sanitizeFanqieFormat(data.fanqieFormat),
    tabs: Array.isArray(data.tabs)
      ? data.tabs
          .filter((item): item is string => typeof item === 'string' && /^https?:\/\//i.test(item))
          .slice(0, 20)
      : [],
    readerTabs: sanitizeReaderTabs(data.readerTabs),
    activeTab: sanitizeActiveTab(data.activeTab),
    readerFontSize: Number.isFinite(fontSize)
      ? clamp(fontSize, READER_FONT_MIN, READER_FONT_MAX)
      : 18,
    readerLineHeight: Number.isFinite(lineHeight)
      ? clamp(lineHeight, READER_LINE_MIN, READER_LINE_MAX)
      : 1.8,
    readerProgress: sanitizeProgress(data.readerProgress),
    readerTitles: sanitizeReaderTitles(data.readerTitles)
  }
}

export function initStore(): void {
  configPath = join(app.getPath('userData'), 'config.json')
  try {
    if (existsSync(configPath)) {
      config = sanitize(JSON.parse(readFileSync(configPath, 'utf-8')))
      if (config.themeMode === 'system') {
        config = { ...config, theme: resolveTheme('system') }
      }
    }
  } catch (error) {
    console.warn('[store] 读取配置失败，使用默认配置', error)
    config = { ...DEFAULT_CONFIG }
  }
}

export function getConfig(): AppConfig {
  return config
}

export function updateConfig(patch: Partial<AppConfig>): void {
  config = { ...config, ...patch }
  if (saveTimer) clearTimeout(saveTimer)
  saveTimer = setTimeout(flushConfig, 300)
}

export function flushConfig(): void {
  if (saveTimer) {
    clearTimeout(saveTimer)
    saveTimer = null
  }
  if (!configPath) return
  try {
    const temporary = configPath + '.tmp'
    writeFileSync(temporary, JSON.stringify(config, null, 2), 'utf-8')
    renameSync(temporary, configPath)
  } catch (error) {
    console.warn('[store] 保存配置失败', error)
  }
}

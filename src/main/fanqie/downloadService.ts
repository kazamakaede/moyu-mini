import { copyFile, mkdir, readFile, readdir, stat, writeFile } from 'node:fs/promises'
import { basename, extname, join, resolve } from 'node:path'
import type {
  FanqieDownloadState,
  FanqieFormat,
  ReaderData
} from '../../shared/types'
import type { TabManager } from '../tabManager'
import { getConfig, updateConfig } from '../store'
import { resolveFanqieTarget } from './bookResolver'
import {
  ensureServer,
  resolveCacheDir,
  resolveDownloaderPath,
  resolveSaveDir,
  stopDownloader
} from './downloaderProcess'
import {
  DownloaderApi,
  DownloaderApiError,
  type DownloaderJob,
  type DownloaderLibraryItem
} from './downloaderApi'
import { epubToText, parseEpub } from './epubParser'
import { bookIdForBytes } from '../readerService'

const IDLE: FanqieDownloadState = {
  phase: 'idle',
  bookId: '',
  title: '',
  author: '',
  format: 'epub',
  progress: 0,
  message: '',
  error: ''
}

export class FanqieDownloadService {
  private state: FanqieDownloadState = { ...IDLE }
  private api: DownloaderApi | null = null
  private jobId: string | null = null
  private pollTimer: ReturnType<typeof setTimeout> | null = null
  private beforePaths = new Set<string>()
  private cancelled = false
  private remoteTitle = ''

  constructor(
    private readonly tabs: TabManager,
    private readonly onChange: () => void
  ) {}

  getState(): FanqieDownloadState {
    return { ...this.state }
  }

  async resolve(): Promise<void> {
    if (this.isBusy()) return
    this.setState({
      ...IDLE,
      phase: 'resolving',
      format: getConfig().fanqieFormat,
      message: '正在读取当前书籍…'
    })
    try {
      const tab = this.tabs.getActiveWebTab()
      if (!tab) throw new Error('当前没有活动的网页标签')
      const target = await resolveFanqieTarget(tab.webContents)
      const api = await ensureServer()
      this.api = api
      const preview = await api.preview(target.previewKey)
      const bookId = String(preview.book_id || target.bookId || '').trim()
      if (!/^\d{6,}$/.test(bookId)) throw new Error('下载器没有返回有效的书籍 ID')
      this.remoteTitle = preview.book_name || ''
      this.setState({
        phase: 'ready',
        bookId,
        title: preview.original_book_name || preview.book_name || target.titleHint || '番茄小说',
        author: preview.author || '',
        message:
          typeof preview.chapter_count === 'number' && preview.chapter_count > 0
            ? `共 ${preview.chapter_count} 章`
            : ''
      })
    } catch (error) {
      this.fail(error)
    }
  }

  async start(format: FanqieFormat): Promise<void> {
    if (this.isBusy()) return
    if (!this.state.bookId) {
      await this.resolve()
      if (!this.state.bookId) return
    }

    this.cancelled = false
    this.setState({
      phase: 'downloading',
      format,
      progress: 0,
      error: '',
      message: '正在准备下载器…'
    })

    try {
      const api = this.api ?? (await ensureServer())
      this.api = api
      await api.setConfig({
        novel_format: format === 'txt' ? 'txt' : 'epub',
        ask_format_after_download: false
      })
      this.beforePaths = new Set((await api.getLibrary()).map((item) => item.rel_path))
      const job = await api.createJob(this.state.bookId)
      this.jobId = job.id
      this.setState({ message: '已加入下载队列' })
      this.schedulePoll()
    } catch (error) {
      this.fail(error)
    }
  }

  async cancel(): Promise<void> {
    const api = this.api
    const id = this.jobId
    this.clearPoll()
    this.jobId = null
    this.cancelled = true
    if (api && id) {
      await api.cancelJob(id).catch(() => undefined)
    }
    this.setState({
      ...IDLE,
      format: getConfig().fanqieFormat,
      message: '已取消下载'
    })
  }

  async probe(): Promise<{ ok: boolean; message: string }> {
    if (!resolveDownloaderPath()) {
      return { ok: false, message: '还没有选择番茄下载器 exe' }
    }
    try {
      const api = await ensureServer()
      this.api = api
      await api.getStatus()
      return {
        ok: true,
        message: `已就绪，成品保存到：${resolveSaveDir()}（下载器缓存在应用数据目录）`
      }
    } catch (error) {
      return { ok: false, message: errorMessage(error) }
    }
  }

  async shutdown(): Promise<void> {
    const api = this.api
    const id = this.jobId
    this.clearPoll()
    this.jobId = null
    if (api && id) {
      await api.cancelJob(id).catch(() => undefined)
    }
    this.api = null
    await stopDownloader()
  }

  private isBusy(): boolean {
    return this.state.phase === 'downloading' || this.state.phase === 'parsing'
  }

  private schedulePoll(): void {
    this.clearPoll()
    this.pollTimer = setTimeout(() => {
      void this.poll()
    }, 1000)
  }

  private clearPoll(): void {
    if (this.pollTimer) {
      clearTimeout(this.pollTimer)
      this.pollTimer = null
    }
  }

  private async poll(): Promise<void> {
    const api = this.api
    const id = this.jobId
    if (!api || !id || this.cancelled) return
    try {
      const job = await api.getJob(id)
      if (!job) {
        this.schedulePoll()
        return
      }
      this.updateProgress(job)
      if (job.state === 'done') {
        await this.finalize(api)
        return
      }
      if (job.state === 'failed') {
        this.fail(new Error(job.message || '下载失败'))
        return
      }
      if (job.state === 'canceled') {
        this.clearPoll()
        this.jobId = null
        this.setState({
          ...IDLE,
          format: this.state.format,
          message: '下载已取消'
        })
        return
      }
      this.schedulePoll()
    } catch (error) {
      this.fail(error)
    }
  }

  private updateProgress(job: DownloaderJob): void {
    if (typeof job.title === 'string' && job.title.trim()) {
      this.remoteTitle = job.title.trim()
    }
    const progress = job.progress ?? {}
    const groupTotal = Number(progress.group_total ?? 0)
    const groupDone = Number(progress.group_done ?? 0)
    const chapterTotal = Number(progress.chapter_total ?? 0)
    const saved = Number(progress.saved_chapters ?? 0)
    let percent = 0
    if (groupTotal > 0) percent = (groupDone / groupTotal) * 100
    else if (chapterTotal > 0) percent = (saved / chapterTotal) * 100
    else if (job.state === 'running') percent = 5
    this.setState({
      progress: Math.min(100, Math.max(0, Math.round(percent))),
      message:
        job.message ||
        (chapterTotal > 0 ? `已保存 ${saved}/${chapterTotal} 章` : '正在下载…')
    })
  }

  private async finalize(api: DownloaderApi): Promise<void> {
    this.clearPoll()
    this.jobId = null
    this.setState({ phase: 'parsing', progress: 100, message: '下载完成，正在整理文件…' })

    try {
      const items = await api.getLibrary()
      const item = this.pickLibraryItem(items)
      const status = await api.getStatus()
      const downloadDir = status.save_dir || resolveCacheDir()
      const outputDir = resolveSaveDir()
      const preferredExt = this.state.format === 'txt' ? '.txt' : '.epub'
      let sourcePath = item ? resolve(downloadDir, item.rel_path) : ''
      const find = async (dir: string, title: string, ext?: string): Promise<string> =>
        (await this.findFileByTitle(dir, title, ext)) ?? ''
      if (!sourcePath || !(await isFile(sourcePath))) {
        sourcePath =
          (await find(downloadDir, this.remoteTitle, preferredExt)) ||
          (await find(downloadDir, this.state.title, preferredExt)) ||
          (await find(outputDir, this.remoteTitle, preferredExt)) ||
          (await find(outputDir, this.state.title, preferredExt))
      }
      if (!sourcePath || !(await isFile(sourcePath))) {
        sourcePath =
          (await find(downloadDir, this.remoteTitle)) ||
          (await find(downloadDir, this.state.title)) ||
          (await find(outputDir, this.remoteTitle)) ||
          (await find(outputDir, this.state.title))
      }

      if (!sourcePath || !(await isFile(sourcePath))) {
        throw new Error(
          `下载完成，但没有找到生成的文件（书名：${this.remoteTitle || this.state.title || '未知'}）`
        )
      }
      await waitForStableFile(sourcePath)
      const filePath = await this.exportToSaveDir(sourcePath, outputDir)
      if (this.state.title) {
        updateConfig({
          readerTitles: { ...getConfig().readerTitles, [filePath]: this.state.title }
        })
      }
      await waitForStableFile(filePath)

      const ext = extname(filePath).toLowerCase()
      const title = this.state.title || basename(filePath, ext)

      if (ext === '.epub' && (this.state.format === 'epub' || this.state.format === 'both')) {
        const bytes = await readFile(filePath)
        const book = await parseEpub(bytes, title)
        if (this.state.format === 'both') {
          await this.writeCompanionTxt(filePath, book, title).catch((error) => {
            console.warn('[fanqie] 派生 TXT 失败', error)
          })
        }
        this.tabs.openReader({
          path: filePath,
          bookId: bookIdForBytes(bytes),
          title: this.state.title || book.title || title,
          author: book.author || this.state.author,
          kind: 'epub',
          chapters: book.chapters
        })
      } else {
        const bytes = await readFile(filePath)
        this.tabs.openReader({
          path: filePath,
          bookId: bookIdForBytes(bytes),
          title,
          author: this.state.author,
          kind: 'text',
          bytes: new Uint8Array(bytes)
        })
      }

      this.setState({
        phase: 'done',
        progress: 100,
        message: '已下载并在阅读器中打开'
      })
    } catch (error) {
      this.fail(error)
    }
  }

  private pickLibraryItem(items: DownloaderLibraryItem[]): DownloaderLibraryItem | null {
    const fresh = items.filter((item) => !this.beforePaths.has(item.rel_path))
    const byId = fresh.find((item) => String(item.book_id ?? '') === this.state.bookId)
    if (byId) return byId
    const byTitle = fresh.find(
      (item) => item.title && this.state.title && item.title.includes(this.state.title)
    )
    if (byTitle) return byTitle
    if (fresh.length > 0) return fresh[fresh.length - 1]
    return items.find((item) => String(item.book_id ?? '') === this.state.bookId) ?? null
  }

  private async writeCompanionTxt(
    epubPath: string,
    book: Awaited<ReturnType<typeof parseEpub>>,
    title: string
  ): Promise<void> {
    const base = epubPath.replace(/\.epub$/i, '')
    await writeFile(`${base}.txt`, epubToText({ ...book, title }), 'utf8')
  }

  /** 下载器把正文和缓存都写在缓存目录；完成后复制一份改名后的成品到用户目录。 */
  private async exportToSaveDir(sourcePath: string, outputDir: string): Promise<string> {
    await mkdir(outputDir, { recursive: true })
    const ext = extname(sourcePath)
    const display = safeFileName(this.state.title || basename(sourcePath, ext))
    const target = join(outputDir, `${display}${ext}`)
    if (resolve(target).toLowerCase() === resolve(sourcePath).toLowerCase()) return target
    try {
      await copyFile(sourcePath, target)
      return target
    } catch (error) {
      console.warn('[fanqie] 复制到保存目录失败，使用缓存文件', error)
      return sourcePath
    }
  }

  private async findFileByTitle(
    dir: string,
    title: string,
    preferredExt?: string
  ): Promise<string | null> {
    if (!title) return null
    const entries = await readdir(dir, { withFileTypes: true }).catch(() => [])
    for (const entry of entries) {
      const path = join(dir, entry.name)
      if (entry.isDirectory()) {
        const nested = await this.findFileByTitle(path, title, preferredExt)
        if (nested) return nested
        continue
      }
      const ext = extname(entry.name).toLowerCase()
      if (ext !== '.epub' && ext !== '.txt') continue
      if (preferredExt && ext !== preferredExt) continue
      if (entry.name.includes(title)) return path
    }
    return null
  }

  private setState(patch: Partial<FanqieDownloadState>): void {
    this.state = { ...this.state, ...patch }
    this.onChange()
  }

  private fail(error: unknown): void {
    this.clearPoll()
    this.jobId = null
    const message = errorMessage(error)
    this.setState({
      phase: 'error',
      error: message,
      message
    })
  }
}

async function isFile(path: string): Promise<boolean> {
  try {
    return (await stat(path)).isFile()
  } catch {
    return false
  }
}

/** 下载器 job 完成时文件可能还在收尾，等大小稳定后再读，避免读到半截内容。 */
async function waitForStableFile(path: string, timeoutMs = 6000): Promise<void> {
  const deadline = Date.now() + timeoutMs
  let lastSize = -1
  let stable = 0
  while (Date.now() < deadline) {
    try {
      const info = await stat(path)
      if (info.size === lastSize) {
        stable += 1
        if (stable >= 3) return
      } else {
        lastSize = info.size
        stable = 0
      }
    } catch {
      stable = 0
    }
    await new Promise((resolveDelay) => setTimeout(resolveDelay, 150))
  }
}

function errorMessage(error: unknown): string {
  if (error instanceof DownloaderApiError && error.status === 429) {
    return '下载器已有任务在运行，请等待当前任务结束'
  }
  return error instanceof Error ? error.message : String(error)
}

function safeFileName(value: string): string {
  return (
    value
      .replace(/[<>:"/\\|?*\u0000-\u001f]/g, '_')
      .replace(/[. ]+$/g, '')
      .trim()
      .slice(0, 120) || '未命名'
  )
}

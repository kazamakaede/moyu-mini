import { app } from 'electron'
import { spawn, type ChildProcess } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { existsSync, mkdirSync } from 'node:fs'
import { createServer } from 'node:net'
import { join, resolve } from 'node:path'
import { getConfig } from '../store'
import { DownloaderApi } from './downloaderApi'

let api: DownloaderApi | null = null
let child: ChildProcess | null = null
let starting: Promise<DownloaderApi> | null = null
let password = ''
let port = 0
let lastStderr = ''

export function resolveSaveDir(): string {
  const configured = getConfig().fanqieSaveDir
  return configured ? resolve(configured) : join(app.getPath('userData'), 'fanqie-books')
}

/** 下载器的断点续传缓存放在应用数据目录，不污染用户的书籍目录。 */
export function resolveCacheDir(): string {
  return join(app.getPath('userData'), 'fanqie-cache')
}

export function resolveDownloaderPath(): string {
  return getConfig().fanqieDownloaderPath
}

export async function ensureServer(): Promise<DownloaderApi> {
  if (api) return api
  if (starting) return starting
  starting = startServer()
    .catch(async (error) => {
      await killChild()
      throw error
    })
    .finally(() => {
      starting = null
    })
  return starting
}

export async function stopDownloader(): Promise<void> {
  starting = null
  await killChild()
}

export function getDownloaderPid(): number | null {
  return child?.pid ?? null
}

async function startServer(): Promise<DownloaderApi> {
  const exe = resolveDownloaderPath()
  if (!exe) throw new Error('还没有选择番茄下载器 exe，请先到设置里选择')
  if (!existsSync(exe)) throw new Error(`找不到番茄下载器：${exe}`)

  const saveDir = resolveCacheDir()
  mkdirSync(saveDir, { recursive: true })
  const dataDir = join(app.getPath('userData'), 'fanqie-downloader')
  mkdirSync(dataDir, { recursive: true })

  port = await pickFreePort()
  password = randomBytes(16).toString('hex')
  const client = new DownloaderApi({
    baseUrl: `http://127.0.0.1:${port}`,
    password
  })

  await launch(exe, dataDir)
  await waitReady(client)

  // save_path 是下载器启动时的快照。目录不一致时先改配置再重启一次，
  // 这样 /api/library 和任务写入目录才会指向同一个地方。
  const status = await client.getStatus()
  const desired = normalizePath(saveDir)
  if (normalizePath(status.save_dir) !== desired) {
    const full = await client.getFullConfig()
    const config =
      full.config && typeof full.config === 'object'
        ? (full.config as Record<string, unknown>)
        : full
    config.save_path = saveDir
    await client.setFullConfig(config)
    await killChild()
    await launch(exe, dataDir)
    await waitReady(client)
  }

  api = client
  return client
}

function pickFreePort(): Promise<number> {
  return new Promise((resolvePort, reject) => {
    const server = createServer()
    server.unref()
    server.once('error', reject)
    server.listen(0, '127.0.0.1', () => {
      const address = server.address()
      const value = address && typeof address === 'object' ? address.port : 0
      server.close(() => {
        if (value > 0) resolvePort(value)
        else reject(new Error('无法分配本地端口'))
      })
    })
  })
}

function launch(exe: string, dataDir: string): Promise<void> {
  lastStderr = ''
  return new Promise((resolveLaunch, reject) => {
    const proc = spawn(exe, ['--server', '--data-dir', dataDir], {
      cwd: dataDir,
      windowsHide: true,
      env: {
        ...process.env,
        TOMATO_WEB_ADDR: `127.0.0.1:${port}`,
        TOMATO_WEB_PASSWORD: password
      },
      stdio: ['ignore', 'pipe', 'pipe']
    })
    child = proc
    proc.stdout?.on('data', () => undefined)
    proc.stderr?.on('data', (chunk: Buffer) => {
      lastStderr = `${lastStderr}${chunk.toString('utf8')}`.slice(-4000)
    })
    proc.once('error', (error) => {
      if (child === proc) child = null
      reject(new Error(`启动番茄下载器失败：${error.message}`))
    })
    proc.once('exit', () => {
      if (child === proc) child = null
      api = null
    })
    proc.once('spawn', () => resolveLaunch())
  })
}

async function waitReady(client: DownloaderApi): Promise<void> {
  const deadline = Date.now() + 20_000
  while (Date.now() < deadline) {
    if (!child) {
      const detail = lastStderr.trim()
      throw new Error(`番茄下载器已退出${detail ? `：${detail}` : ''}`)
    }
    try {
      await client.getStatus()
      return
    } catch {
      await delay(250)
    }
  }
  const detail = lastStderr.trim()
  throw new Error(`番茄下载器启动超时${detail ? `：${detail}` : ''}`)
}

async function killChild(): Promise<void> {
  const proc = child
  child = null
  api = null
  if (!proc?.pid) return

  if (process.platform === 'win32') {
    await new Promise<void>((resolveKill) => {
      const killer = spawn('taskkill', ['/PID', String(proc.pid), '/T', '/F'], {
        windowsHide: true,
        stdio: 'ignore'
      })
      killer.once('exit', () => resolveKill())
      killer.once('error', () => resolveKill())
    })
    return
  }
  proc.kill('SIGTERM')
}

function normalizePath(value: unknown): string {
  if (typeof value !== 'string' || !value.trim()) return ''
  try {
    return resolve(value).toLowerCase()
  } catch {
    return value.toLowerCase()
  }
}

function delay(ms: number): Promise<void> {
  return new Promise((resolveDelay) => setTimeout(resolveDelay, ms))
}

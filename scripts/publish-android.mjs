import { execFileSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { createReadStream } from 'node:fs'
import { copyFile, mkdir, readFile, stat } from 'node:fs/promises'
import { join, resolve } from 'node:path'

const root = resolve(import.meta.dirname, '..')

try {
  process.loadEnvFile(join(root, '.env'))
} catch {
  // 环境变量也可以从外部注入
}

const {
  ANDROID_RELEASE_HOST = 'ubuntu@162.14.110.215',
  ANDROID_RELEASE_DIR = '/var/www/moyu/android',
  ANDROID_RELEASE_BASE_URL = 'https://moyu.liaoym.cloud'
} = process.env

const gradlePath = join(root, 'android', 'app', 'build.gradle.kts')
const gradle = await readFile(gradlePath, 'utf8')
const versionName = /versionName\s*=\s*"([^"]+)"/.exec(gradle)?.[1]
const versionCodeRaw = /versionCode\s*=\s*(\d+)/.exec(gradle)?.[1]
if (!versionName || !versionCodeRaw) {
  console.error('无法从 android/app/build.gradle.kts 读取 versionName / versionCode')
  process.exit(1)
}
if (!/^[0-9A-Za-z._-]+$/.test(versionName)) {
  console.error(`versionName 含有不支持的字符：${versionName}`)
  process.exit(1)
}
const versionCode = Number(versionCodeRaw)

const changelogText = await readFile(join(root, 'android', 'CHANGELOG.md'), 'utf8').catch(() => null)
function changelogNotes(text, version) {
  if (!text) return []
  const lines = text.split(/\r?\n/)
  const heading = new RegExp(`^##\\s+v?${version.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}\\s*$`)
  const start = lines.findIndex((line) => heading.test(line.trim()))
  if (start < 0) return []
  const notes = []
  for (let i = start + 1; i < lines.length; i++) {
    const raw = lines[i].trim()
    if (/^##\s+/.test(raw)) break
    const match = /^[-*]\s+(.+)$/.exec(raw)
    if (match) notes.push(match[1].trim())
  }
  return notes
}
const notes = changelogNotes(changelogText, versionName)
if (notes.length === 0) {
  console.warn(`未在 android/CHANGELOG.md 找到 v${versionName} 的更新日志，notes 将为空`)
}

const apkName = `MOYU-Reader-${versionName}.apk`
const distApk = join(root, 'android', 'dist', apkName)
const buildApk = join(root, 'android', 'app', 'build', 'outputs', 'apk', 'release', 'app-release.apk')

const buildInfo = await stat(buildApk).catch(() => null)
if (buildInfo?.isFile() && buildInfo.size > 0) {
  await mkdir(join(root, 'android', 'dist'), { recursive: true })
  await copyFile(buildApk, distApk)
  console.log(`已复制构建产物到 ${distApk}`)
} else {
  const distInfo = await stat(distApk).catch(() => null)
  if (!distInfo?.isFile() || distInfo.size === 0) {
    console.error(`找不到 APK：${distApk} 或 ${buildApk}`)
    console.error('请先运行 cd android && ./gradlew.bat :app:assembleRelease')
    process.exit(1)
  }
}

const apkInfo = await stat(distApk)
const size = apkInfo.size
const sizeLabel = `${(size / 1024 / 1024).toFixed(1)} MB`

async function sha256(path) {
  const hash = createHash('sha256')
  for await (const chunk of createReadStream(path)) hash.update(chunk)
  return hash.digest('hex')
}

const apkSha256 = await sha256(distApk)

const baseUrl = ANDROID_RELEASE_BASE_URL.replace(/\/+$/, '')
const remoteDir = ANDROID_RELEASE_DIR.replace(/\/+$/, '')
const remoteVersionDir = `${remoteDir}/${versionName}`
const remoteApkPath = `${remoteVersionDir}/${apkName}`
const remoteApkTmpPath = `${remoteVersionDir}/.${apkName}.tmp`
const remoteManifestPath = `${remoteDir}/latest.json`
const remoteManifestTmpPath = `${remoteDir}/.latest.json.tmp`
const manifestUrl = `${baseUrl}/android/latest.json`
const apkUrl = `${baseUrl}/android/${versionName}/${apkName}`

function remoteQuote(value) {
  return `'${value.replace(/'/g, `'\\''`)}'`
}

const sshOptions = ['-o', 'BatchMode=yes', '-o', 'ConnectTimeout=15']
function ssh(command, options = {}) {
  return execFileSync('ssh', [...sshOptions, ANDROID_RELEASE_HOST, command], {
    encoding: 'utf8',
    stdio: ['pipe', 'pipe', 'inherit'],
    ...options
  })
}
function sshUpload(command, data) {
  execFileSync('ssh', [...sshOptions, ANDROID_RELEASE_HOST, command], {
    input: data,
    stdio: ['pipe', 'inherit', 'inherit']
  })
}

async function fetchExistingVersion(url) {
  let response
  try {
    response = await fetch(url, { cache: 'no-store' })
  } catch {
    return null
  }
  if (response.status === 404) return null
  if (!response.ok) throw new Error(`HTTP ${response.status}`)
  const json = await response.json().catch(() => null)
  const code = Number(json?.versionCode)
  return Number.isFinite(code) ? { code, versionName: json?.versionName } : null
}

const existing = await fetchExistingVersion(manifestUrl).catch((error) => {
  console.error(`读取线上更新清单失败：${error?.message || error}`)
  process.exit(1)
})
if (existing && existing.code >= versionCode) {
  console.error(
    `线上已有 versionCode ${existing.code}（v${existing.versionName ?? '?'}），` +
      `本地是 versionCode ${versionCode}（v${versionName}）`
  )
  console.error('请先提升 android/app/build.gradle.kts 的 versionCode（并同步 versionName）再发布。')
  process.exit(1)
}

console.log(`MOYU-Reader v${versionName} (versionCode ${versionCode})`)
console.log(`  ${apkName.padEnd(24)} ${sizeLabel.padStart(8)}  ${apkSha256}`)
console.log(`  更新日志: ${notes.length} 条`)

console.log(`上传 APK 到 ${ANDROID_RELEASE_HOST}:${remoteApkPath}`)
ssh(`mkdir -p ${remoteQuote(remoteVersionDir)}`)
sshUpload(`cat > ${remoteQuote(remoteApkTmpPath)}`, await readFile(distApk))
ssh(`mv -f ${remoteQuote(remoteApkTmpPath)} ${remoteQuote(remoteApkPath)} && chmod 644 ${remoteQuote(remoteApkPath)}`)

const remoteSha = ssh(`sha256sum ${remoteQuote(remoteApkPath)}`).trim().split(/\s+/)[0]
if (remoteSha !== apkSha256) {
  console.error(`服务器 APK 校验失败：期望 ${apkSha256}，实际 ${remoteSha}`)
  process.exit(1)
}
const apkResponse = await fetch(apkUrl, { method: 'HEAD', cache: 'no-store' })
if (!apkResponse.ok) {
  console.error(`APK 直链不可访问：${apkUrl}（HTTP ${apkResponse.status}）`)
  process.exit(1)
}
console.log(`  APK 上传完成  HTTP ${apkResponse.status}`)

const manifest = {
  versionCode,
  versionName,
  url: apkUrl,
  size,
  sha256: apkSha256,
  notes
}
const manifestText = `${JSON.stringify(manifest, null, 2)}\n`
sshUpload(`cat > ${remoteQuote(remoteManifestTmpPath)}`, manifestText)
ssh(`mv -f ${remoteQuote(remoteManifestTmpPath)} ${remoteQuote(remoteManifestPath)} && chmod 644 ${remoteQuote(remoteManifestPath)}`)

const manifestResponse = await fetch(manifestUrl, { cache: 'no-store' })
const published = manifestResponse.ok ? await manifestResponse.json().catch(() => null) : null
if (!published || published.versionCode !== versionCode || published.sha256 !== apkSha256) {
  console.error(`更新清单校验失败：${manifestUrl}`)
  process.exit(1)
}
console.log(`  更新清单上传完成  HTTP ${manifestResponse.status}`)

const remoteLatestApkPath = `${remoteDir}/MOYU-Reader.apk`
const remoteLatestApkTmpPath = `${remoteDir}/.MOYU-Reader.apk.tmp`
ssh(
  `cp ${remoteQuote(remoteApkPath)} ${remoteQuote(remoteLatestApkTmpPath)} && ` +
    `mv -f ${remoteQuote(remoteLatestApkTmpPath)} ${remoteQuote(remoteLatestApkPath)} && ` +
    `chmod 644 ${remoteQuote(remoteLatestApkPath)}`
)
const latestApkResponse = await fetch(`${baseUrl}/android/MOYU-Reader.apk`, {
  method: 'HEAD',
  cache: 'no-store'
})
if (!latestApkResponse.ok) {
  console.error(`固定下载链接不可访问：${baseUrl}/android/MOYU-Reader.apk（HTTP ${latestApkResponse.status}）`)
  process.exit(1)
}
console.log(`  固定下载链接已更新  HTTP ${latestApkResponse.status}`)

console.log('更新清单：')
console.log(`  ${manifestUrl}`)
console.log('APK 地址：')
console.log(`  ${apkUrl}`)

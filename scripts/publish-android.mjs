import { createHash } from 'node:crypto'
import { createReadStream } from 'node:fs'
import { copyFile, mkdir, readFile, stat } from 'node:fs/promises'
import { join, resolve } from 'node:path'
import COS from 'cos-nodejs-sdk-v5'

const root = resolve(import.meta.dirname, '..')

try {
  process.loadEnvFile(join(root, '.env'))
} catch {
  // 环境变量也可以从外部注入
}

const {
  COS_SECRET_ID,
  COS_SECRET_KEY,
  COS_BUCKET,
  COS_REGION = 'ap-guangzhou',
  COS_PREFIX = 'moyu-mini'
} = process.env

for (const [name, value] of Object.entries({ COS_SECRET_ID, COS_SECRET_KEY, COS_BUCKET })) {
  if (!value) {
    console.error(`缺少环境变量 ${name}，请先在项目根目录的 .env 中配置`)
    process.exit(1)
  }
}

const gradlePath = join(root, 'android', 'app', 'build.gradle.kts')
const gradle = await readFile(gradlePath, 'utf8')
const versionName = /versionName\s*=\s*"([^"]+)"/.exec(gradle)?.[1]
const versionCodeRaw = /versionCode\s*=\s*(\d+)/.exec(gradle)?.[1]
if (!versionName || !versionCodeRaw) {
  console.error('无法从 android/app/build.gradle.kts 读取 versionName / versionCode')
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

const cos = new COS({ SecretId: COS_SECRET_ID, SecretKey: COS_SECRET_KEY })
const manifestKey = `${COS_PREFIX}/android/latest.json`
// COS 默认域名拒绝分发 .apk 后缀或 APK Content-Type 的文件，
// 因此对象名用 .bin、类型用 octet-stream；客户端下载后按 APK 校验并安装。
const apkObjectName = `MOYU-Reader-${versionName}.bin`
const apkKey = `${COS_PREFIX}/android/${versionName}/${apkObjectName}`
const urlFor = (key) => `https://${COS_BUCKET}.cos.${COS_REGION}.myqcloud.com/${key}`
const manifestUrl = urlFor(manifestKey)
const apkUrl = urlFor(apkKey)

try {
  const response = await fetch(manifestUrl, { cache: 'no-store' })
  if (response.ok) {
    const existing = await response.json().catch(() => null)
    const existingCode = Number(existing?.versionCode)
    if (Number.isFinite(existingCode) && existingCode >= versionCode) {
      console.error(
        `COS 上已有 versionCode ${existingCode}（v${existing?.versionName ?? '?'}），` +
          `本地是 versionCode ${versionCode}（v${versionName}）`
      )
      console.error('请先提升 android/app/build.gradle.kts 的 versionCode（并同步 versionName）再发布。')
      process.exit(1)
    }
  } else if (response.status !== 404) {
    throw new Error(`HTTP ${response.status}`)
  }
} catch (error) {
  console.error(`读取线上更新清单失败：${error?.message || error}`)
  process.exit(1)
}

function putBuffer(key, body, contentType, cacheControl) {
  return new Promise((resolvePut, reject) => {
    cos.putObject(
      {
        Bucket: COS_BUCKET,
        Region: COS_REGION,
        Key: key,
        Body: body,
        ContentType: contentType,
        CacheControl: cacheControl
      },
      (error, data) => {
        if (error) reject(error)
        else resolvePut(data)
      }
    )
  })
}

function head(key) {
  return new Promise((resolveHead, reject) => {
    cos.headObject({ Bucket: COS_BUCKET, Region: COS_REGION, Key: key }, (error, data) => {
      if (error) reject(error)
      else resolveHead(data)
    })
  })
}

console.log(`MOYU-Reader v${versionName} (versionCode ${versionCode})`)
console.log(`  ${apkName.padEnd(24)} ${sizeLabel.padStart(8)}  ${apkSha256}`)
console.log(`  更新日志: ${notes.length} 条`)

console.log(`上传 APK 到 cos://${COS_BUCKET}/${apkKey}`)
await putBuffer(
  apkKey,
  await readFile(distApk),
  'application/octet-stream',
  'public, max-age=31536000, immutable'
)
const apkHead = await head(apkKey)
console.log(`  APK 上传完成  HTTP ${apkHead.statusCode}`)

const manifest = {
  versionCode,
  versionName,
  url: apkUrl,
  size,
  sha256: apkSha256,
  notes
}
await putBuffer(
  manifestKey,
  `${JSON.stringify(manifest, null, 2)}\n`,
  'application/json; charset=utf-8',
  'no-cache'
)
const manifestHead = await head(manifestKey)
console.log(`  更新清单上传完成  HTTP ${manifestHead.statusCode}`)
console.log('更新清单：')
console.log(`  ${manifestUrl}`)
console.log('APK 地址：')
console.log(`  ${apkUrl}`)

import { createHash } from 'node:crypto'
import { execFileSync } from 'node:child_process'
import { createReadStream } from 'node:fs'
import { readFile, stat, writeFile } from 'node:fs/promises'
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

const pkg = JSON.parse(await readFile(join(root, 'package.json'), 'utf8'))
const version = pkg.version
const distDir = join(root, 'dist')
const siteHtml = join(root, 'site', 'index.html')

const artifacts = [
  { id: 'setup', name: `MOYU-MINI-${version}-setup.exe` },
  { id: 'portable', name: `MOYU-MINI-${version}-portable.exe` }
].map((artifact) => ({ ...artifact, path: join(distDir, artifact.name) }))

for (const artifact of artifacts) {
  const info = await stat(artifact.path).catch(() => null)
  if (!info?.isFile() || info.size === 0) {
    console.error(`找不到安装包：${artifact.path}`)
    console.error('请先运行 npm run dist 打包当前版本')
    process.exit(1)
  }
  artifact.size = info.size
}

let androidArtifact = null
try {
  const gradle = await readFile(join(root, 'android', 'app', 'build.gradle.kts'), 'utf8')
  const androidVersion = /versionName\s*=\s*"([^"]+)"/.exec(gradle)?.[1]
  if (androidVersion) {
    const androidName = `MOYU-Reader-${androidVersion}.apk`
    const androidPath = join(root, 'android', 'dist', androidName)
    const androidInfo = await stat(androidPath).catch(() => null)
    if (androidInfo?.isFile() && androidInfo.size > 0) {
      androidArtifact = {
        id: 'android',
        name: androidName,
        version: androidVersion,
        path: androidPath,
        size: androidInfo.size
      }
    }
  }
} catch {
  // Android 工程不存在时忽略
}

const sizeLabelOf = (size) => {
  const mb = size / 1024 / 1024
  return `${mb >= 100 ? Math.round(mb) : mb.toFixed(1)} MB`
}
for (const artifact of artifacts) artifact.sizeLabel = sizeLabelOf(artifact.size)
if (androidArtifact) androidArtifact.sizeLabel = sizeLabelOf(androidArtifact.size)

async function sha256(path) {
  const hash = createHash('sha256')
  for await (const chunk of createReadStream(path)) hash.update(chunk)
  return hash.digest('hex')
}

console.log(`MOYU-MINI v${version}`)
for (const artifact of artifacts) {
  artifact.sha256 = await sha256(artifact.path)
  console.log(`  ${artifact.id.padEnd(8)} ${artifact.sizeLabel.padStart(8)}  ${artifact.sha256}`)
}
if (androidArtifact) {
  androidArtifact.sha256 = await sha256(androidArtifact.path)
  console.log(
    `  ${androidArtifact.id.padEnd(8)} ${androidArtifact.sizeLabel.padStart(8)}  ${androidArtifact.sha256}`
  )
}

const cos = new COS({ SecretId: COS_SECRET_ID, SecretKey: COS_SECRET_KEY })
const keyFor = (artifact) => `${COS_PREFIX}/${version}/${artifact.name}`
const urlFor = (artifact) =>
  `https://${COS_BUCKET}.cos.${COS_REGION}.myqcloud.com/${keyFor(artifact)}`

function upload(localPath, key, label) {
  return new Promise((resolveUpload, reject) => {
    let lastPercent = -20
    cos.sliceUploadFile(
      {
        Bucket: COS_BUCKET,
        Region: COS_REGION,
        Key: key,
        FilePath: localPath,
        onProgress: ({ percent }) => {
          const pct = Math.round(percent * 100)
          if (pct >= lastPercent + 20 && pct < 100) {
            lastPercent = pct
            console.log(`  ${label} ${pct}%`)
          }
        }
      },
      (error, data) => {
        if (error) reject(error)
        else resolveUpload(data)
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

function putText(key, body, contentType) {
  return new Promise((resolvePut, reject) => {
    cos.putObject(
      {
        Bucket: COS_BUCKET,
        Region: COS_REGION,
        Key: key,
        Body: body,
        ContentType: contentType,
        CacheControl: 'no-cache'
      },
      (error, data) => {
        if (error) reject(error)
        else resolvePut(data)
      }
    )
  })
}

console.log(`上传到 cos://${COS_BUCKET}/${COS_PREFIX}/${version}/`)
for (const artifact of artifacts) {
  await upload(artifact.path, keyFor(artifact), artifact.id)
  const result = await head(keyFor(artifact))
  console.log(`  ${artifact.id.padEnd(8)} 上传完成  HTTP ${result.statusCode}`)
}

const sumsPath = join(distDir, 'SHA256SUMS.txt')
await writeFile(
  sumsPath,
  `${artifacts.map((artifact) => `${artifact.sha256} *${artifact.name}`).join('\n')}\n`
)
await upload(sumsPath, `${COS_PREFIX}/${version}/SHA256SUMS.txt`, 'SHA256SUMS')
console.log('  SHA256SUMS.txt 上传完成')

// 更新清单最后上传，避免客户端在安装包没传完时看到新版本。
const latestPath = join(distDir, 'latest.yml')
const latestSource = await readFile(latestPath, 'utf8').catch(() => null)
if (!latestSource) {
  console.error('找不到 dist/latest.yml，请确认 package.json 的 build.publish 已配置')
  console.error('并重新运行 npm run dist')
  process.exit(1)
}
const setupArtifact = artifacts.find((artifact) => artifact.id === 'setup')
const latestYml = latestSource.replaceAll(
  setupArtifact.name,
  `${version}/${setupArtifact.name}`
)
const latestKey = `${COS_PREFIX}/latest.yml`
await putText(latestKey, latestYml, 'text/yaml; charset=utf-8')
const latestResult = await head(latestKey)
console.log(`  latest.yml 上传完成  HTTP ${latestResult.statusCode}`)

// GitHub 是自动更新的主源，清单必须作为 Release 资产存在；发布 Release 前上传。
try {
  execFileSync('gh', ['release', 'upload', `v${version}`, latestPath, '--clobber'], {
    stdio: 'inherit'
  })
  console.log('  latest.yml 已上传到 GitHub Release')
} catch {
  console.warn('  latest.yml 上传 GitHub 失败，请手动执行：')
  console.warn(`  gh release upload v${version} dist/latest.yml --clobber`)
}

let html = await readFile(siteHtml, 'utf8')
html = html.replace(/\?v=\d+\.\d+\.\d+/g, `?v=${version}`)
html = html.replace(/(<span\b[^>]*data-version[^>]*>)[^<]*(<\/span>)/g, `$1v${version}$2`)

function applySiteArtifact(htmlText, id, url, sizeLabel, sha) {
  let next = htmlText.replace(
    new RegExp(`<a\\b[^>]*data-download="${id}"[^>]*>`, 'g'),
    (tag) => tag.replace(/href="[^"]*"/, `href="${url}"`)
  )
  next = next.replace(
    new RegExp(`(<span\\b[^>]*data-size="${id}"[^>]*>)[^<]*(</span>)`, 'g'),
    `$1${sizeLabel}$2`
  )
  next = next.replace(
    new RegExp(`(<code\\b[^>]*data-sha="${id}"[^>]*>)[^<]*(</code>)`, 'g'),
    `$1${sha}$2`
  )
  next = next.replace(
    new RegExp(`<button\\b[^>]*data-copy-sha="${id}"[^>]*>`, 'g'),
    (tag) => tag.replace(/data-copy="[^"]*"/, `data-copy="${sha}"`)
  )
  return next
}

for (const artifact of artifacts) {
  html = applySiteArtifact(html, artifact.id, urlFor(artifact), artifact.sizeLabel, artifact.sha256)
}
if (androidArtifact) {
  const androidUrl = `https://moyu.liaoym.cloud/android/${androidArtifact.version}/${androidArtifact.name}`
  html = applySiteArtifact(
    html,
    androidArtifact.id,
    androidUrl,
    androidArtifact.sizeLabel,
    androidArtifact.sha256
  )
}

await writeFile(siteHtml, html)
console.log(`site/index.html 已更新到 v${version}`)
console.log('下载地址：')
for (const artifact of artifacts) console.log(`  ${urlFor(artifact)}`)
if (androidArtifact) {
  console.log(
    `  https://moyu.liaoym.cloud/android/${androidArtifact.version}/${androidArtifact.name}`
  )
} else {
  console.warn('  [Android] 未找到 Android APK，请先构建并放到 android/dist/')
}
console.log('更新清单：')
console.log(
  `  https://${COS_BUCKET}.cos.${COS_REGION}.myqcloud.com/${COS_PREFIX}/latest.yml`
)
console.log('下一步：把 site/ 部署到服务器 /var/www/moyu')

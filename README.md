<p align="center">
  <img src="./build/icon.png" alt="MOYU-MINI" width="128" />
</p>

<h1 align="center">MOYU-MINI</h1>

<p align="center">
  摸鱼迷你窗 · Windows 透明隐身小窗浏览器 + Android 原生阅读器
</p>

<p align="center">
  <a href="./README.en.md">English</a> | 简体中文
</p>

<p align="center">
  <a href="https://moyu.liaoym.cloud"><img alt="Website" src="https://img.shields.io/badge/Website-moyu.liaoym.cloud-2f7cf6?logo=googlechrome&logoColor=white" /></a>
  <a href="./LICENSE"><img alt="License" src="https://img.shields.io/badge/License-MIT-blue.svg" /></a>
  <img alt="Electron" src="https://img.shields.io/badge/Electron-45-47848f?logo=electron&logoColor=white" />
  <img alt="Vue" src="https://img.shields.io/badge/Vue-3-42b883?logo=vue.js&logoColor=white" />
  <img alt="TypeScript" src="https://img.shields.io/badge/TypeScript-6-3178c6?logo=typescript&logoColor=white" />
  <img alt="Windows" src="https://img.shields.io/badge/Platform-Windows%2011-0078d4?logo=windows&logoColor=white" />
  <img alt="Android" src="https://img.shields.io/badge/Platform-Android%208%2B-3ddc84?logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.0-7f52ff?logo=kotlin&logoColor=white" />
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-1.7-4285f4?logo=jetpackcompose&logoColor=white" />
</p>

<p align="center">
  <a href="https://moyu.liaoym.cloud">
    <img src="./.github/assets/download-zh.svg" alt="下载 MOYU-MINI" />
  </a>
</p>

## 概述

moyu-mini 是 Windows 11 上的透明隐身小窗浏览器。它把网页、B 站、番茄小说和本地小说放进一个无边框、可置顶、可一键隐身的小窗口里：工作时贴在屏幕角落，鼠标移开就消失，移回来又出现。

窗口由单个宿主页面承载界面：网页标签和阅读器运行在宿主内的 `<webview>` 中，设置与教程是宿主里的覆盖层；程序常驻系统托盘，不占任务栏。隐身不是把窗口 `hide()`，而是把整窗透明度归零并开启鼠标穿透，因此没有系统窗口的显示/消失动画，也不会打断正在播放的网页媒体（触发隐身时会先暂停）。

除了浏览网页，它还内置 TXT/MD/LOG/EPUB 阅读器，并支持把番茄小说一键下载到本地离线阅读。仓库同时包含一个独立度很高的 Android 原生阅读器 `android/`：可单独安装使用，支持本地阅读、番茄书城下载、在线字体库、文件关联打开和跨设备进度同步，详见下方「Android 原生阅读器」。v0.1.2 起支持耳机感知静音：没有连接耳机时默认静音，避免小窗突然外放；v0.1.3 起支持番茄离线下载与 EPUB 阅读；v0.1.4 起修复窗口尺寸记忆与启动恢复，并加入标签栏/工具栏平滑滚动和阅读切章动画；v0.1.5 起修复首次切换标签与托盘唤回时的闪烁；v0.1.6 起加入首次启动使用教程，主题默认浅色并支持跟随系统；v0.1.7 起加入检查更新，优先 GitHub Releases、COS 兜底；v0.1.8 起改为单合成面架构（`<webview>` 标签、设置/教程覆盖层），修复启动、设置、教程与本地小说加载时的闪屏，并移除标签栏加载小圆点；v0.1.9 起加入阅读器沉浸模式：从浏览器工具栏进入，隐藏顶部标签栏和浏览器工具栏，正文上移填满，支持 Esc 或左下角按钮退出；v0.2.0 起支持 Windows 与 Android 阅读进度同步，并新增 Android 原生阅读器（书城下载、在线字体、文件关联打开与音量键翻页）；v0.2.1 修复桌面端阅读器同步进度热更新并统一两端 EPUB 章节索引。

## 功能

| 方面 | 能力 |
| --- | --- |
| 窗口 | 无边框透明窗口、整窗透明度 5%–100%、默认置顶、四角圆角、托盘常驻、任务栏不显示 |
| 隐身 | 鼠标移开 100ms 后透明度归零并鼠标穿透，移回原位置恢复；隐身时暂停网页媒体 |
| 标签 | 每个标签一个 `<webview>`，独立浏览上下文；网页里的新窗口链接转为应用内标签；启动时恢复网页标签和本地阅读标签 |
| 导航 | 地址栏输入网址或搜索内容、前进 / 后退 / 刷新、自定义搜索引擎与起始页 |
| 阅读 | 打开 TXT/MD/LOG/EPUB，自动分章、章节切换、按文件保存阅读进度、字号与行距可调；浏览器工具栏可进入沉浸阅读，隐藏外部工具栏，Esc 或左下角按钮退出 |
| 番茄小说 | 工具栏直达书架；书架/书城走桌面版，阅读页切手机 UA；按窗口宽度自适应缩放；阅读页提供 A− / A+ 字号调节 |
| 番茄离线 | 在番茄书籍页一键下载当前书，可选 TXT、EPUB 或两种都要；下载器缓存放在应用数据目录，成品按原书名保存到指定目录，重复下载只补新增章节 |
| B 站 | 桌面布局按窗口内容宽度整体缩放，小窗里不再横向溢出；登录弹窗按窗口尺寸等比缩放 |
| 音频 | 只有默认输出是耳机（或在设置里手动指定的安全设备）时才允许发声；工具栏一键静音；每次连接默认静音 |
| 外观 | 深色 / 浅色 / 跟随系统主题，标签栏、工具栏、起始页、阅读器同步切换 |
| 配置 | 窗口位置、透明度、置顶、隐身、主题、标签、阅读进度、阅读标签与排版持久化到 `userData/config.json` |
| 更新 | 设置页检查更新；有新版本时工具栏设置图标显示红点；可选自动下载并在退出时安装；优先 GitHub Releases，失败时回退 COS |
| 打包 | electron-builder 生成 NSIS 安装包与免安装单文件，图标为 `build/icon.ico` |
| 阅读同步 | Windows 与 Android 用同一同步码配对，经自建 HTTPS 服务同步阅读进度（仅进度，不含书籍和排版），按 `updatedAt` 最后写入优先 |

## 番茄离线阅读

番茄网页读到一半可能会被引导到 App。这个功能把书交给本地 [Tomato-Novel-Downloader](https://github.com/zhongbai2333/Tomato-Novel-Downloader) 下载，再用内置阅读器离线读：

1. 在设置 → 番茄下载里选择 `TomatoNovelDownloader.exe`、成品保存目录和默认格式。
2. 在番茄书籍详情页或阅读页点工具栏的下载按钮。
3. 选择 TXT、EPUB 或“两种都要”；“两种都要”只下载一次 EPUB，再派生 TXT。

下载器的断点续传缓存放在 `%APPDATA%\moyu-mini\fanqie-cache`，成品按原书名复制到保存目录。再次下载同一本书时只补新增章节，并覆盖同名成品；阅读进度按文件路径保留。只支持公开可读内容，VIP/登录书无法下载。下载器是独立的第三方 MIT 项目，不随 moyu-mini 打包。

## 平台

| 平台 | 要求 | 安装包 |
| --- | --- | --- |
| Windows | Windows 11，x64 | NSIS 安装包、免安装单文件（桌面端 v0.2.1） |
| Android | Android 8.0+（API 26+） | 签名 APK（Android 阅读器 v0.3.0，版本号独立） |

## Android 原生阅读器

`android/` 是一个可以单独拎出来使用的原生 Android 阅读器项目（Kotlin + Jetpack Compose，包名 `com.kazamakaede.moyureader`），无广告、无统计 SDK，书籍、进度、封面和字体缓存全部保存在本机。

### 阅读体验

- 左右翻页的分页阅读器：点按屏幕左右 1/3 翻页、点按中间显隐工具栏；支持音量键翻页——**音量下 = 下一页，音量上 = 上一页**，阅读器内不会改动系统音量。
- 每页顶部显示当前章节标题，章节首页展示「第 N 章 · 共 M 章」和章节大标题；适配挖孔/刘海屏顶部安全区，工具栏覆盖在正文上方，不为工具栏留空白。
- 字号 12–32、行距 1.4–2.0、浅色 / 深色 / 跟随系统主题；系统开启「减少动画」时自动关闭弹簧动效。
- 本地导入 TXT / MD / LOG / EPUB 并自动分章；EPUB 解析会跳过导航目录和简介等附加页，只保留正文章节。

### 书城

- 番茄男频 / 女频的阅读榜与新书榜，以及书名 / 作者搜索；查看详情并直接下载 EPUB，下载完成自动加入书架。
- 榜单和封面按 30 分钟缓存，进入 App 后后台静默预加载；刷新只拉榜单 ID 做 diff，只为新上榜书籍补详情；封面按书籍 ID 稳定缓存。
- 连载书更新提醒：启动时静默检查已下载的未完结书籍，有新章节时书架封面显示「更新」角标；点开可查看本地/最新章节数并一键更新，更新会重新下载整本 EPUB、替换本地文件并按章节标题迁移阅读进度，不产生重复书。
- 书城依赖服务器上部署的 Tomato-Novel-Downloader Web 服务（默认 `https://moyu.liaoym.cloud/tomato/`，需要在书城设置里填写访问密码）。

### 字体

- 内置系统宋体 / 黑体，并接入在线开源字体库（`https://moyu.liaoym.cloud/fonts/`）：霞鹜文楷、朱雀仿宋、思源黑体、悠哉字体、得意黑，均为 SIL OFL 1.1 字体。
- 字体列表和极小的预览子集按需拉取，字体本体按需下载并缓存到本机，离线可用；选中后同时用于正文、章节标题和设置预览，并自动重新分页。
- 支持导入本地 TTF / OTF / TTC 字体，可删除；删除当前选中字体会回退系统宋体。后续新增字体只需在服务器 `/var/www/moyu/fonts/` 放文件和更新 `index.json`，App 无需发版。

### 文件关联与界面

- 注册为 TXT / EPUB 的「用其他应用打开」目标：从微信、文件管理器等选择摸鱼阅读后，文件会复制到 App 私有目录并直接进入阅读器；同一文件再次打开不重复导入且保留进度。
- 底部悬浮玻璃 Tab 栏切换书架 / 书城；支持系统返回手势、深色状态栏图标和透明导航栏（小白条沉浸）。

### 进度同步

- 与 Windows 桌面端共用同一协议：以文件字节的 SHA-256 作为 `bookId`，按章节标题 + 章节下标匹配位置，按 `updatedAt`（相同按 `deviceId`）做 LWW 合并。
- Windows 端在 设置 → 阅读同步 生成同步码，Android 端在 设置 里填入同一个同步码；默认服务地址 `https://moyu.liaoym.cloud`。只同步阅读进度元数据，不同步书籍文件、封面和排版。

### 安装与构建

- 从 [官网下载区](https://moyu.liaoym.cloud/#download) 或 GitHub Releases 下载 `MOYU-Reader-<版本>.apk` 安装。
- 源码构建：

```bash
cd android
./gradlew.bat testDebugUnitTest      # 单元测试
./gradlew.bat assembleRelease        # 签名 release APK -> app/build/outputs/apk/release/app-release.apk
```

release 签名配置位于 `android/keystore.properties` 与 `android/signing/`（不入库，需自行提供）。主要目录：`data/`（TXT/EPUB 解析、SQLite 书库、同步客户端、书城/下载管理器、字体管理）、`ui/`（书架、书城、分页阅读器、设置与通用组件）。

## 进度同步服务

`sync-service/` 是 Windows 与 Android 共用的阅读进度同步服务：Spring Boot 3 + SQLite，`POST /api/v1/spaces` 生成同步码，`GET/PUT /api/v1/progress` 增量拉取与 LWW 推送。线上地址 `https://moyu.liaoym.cloud`，nginx 将 `/api/` 反向代理到服务器 `127.0.0.1:18787`（systemd `moyu-sync.service`，数据库 `/var/lib/moyu-sync/sync.db`）。服务端只保存阅读进度元数据，不保存书籍文件。

```bash
cd sync-service && mvn -q -DskipTests package
```

## 开发

需要 Node.js 22 或更高版本（开发时使用 Node 24 / npm 11）。

```bash
npm install
npm run dev
```

国内网络如果 Electron 二进制下载失败，先设置镜像再重试：

```bash
ELECTRON_MIRROR=https://npmmirror.com/mirrors/electron/ npm install
```

常用命令：

```bash
npm run dev         # 开发模式（electron-vite，渲染层 HMR）
npm run typecheck   # tsc（node）+ vue-tsc（web）双端类型检查
npm run build       # 构建到 out/
npm run dist        # 打包 NSIS 安装包 + 免安装单文件到 dist/
npm run dist:dir    # 只生成免安装目录（调试打包结果用）
npm run release:cos # 上传安装包到 COS 并回写官网下载信息（需 .env）
cd android && ./gradlew.bat testDebugUnitTest   # Android 单元测试
cd android && ./gradlew.bat assembleRelease     # Android 签名 release APK
cd sync-service && mvn -q -DskipTests package   # 构建同步服务 jar
```

首次打包会下载 Electron 与 NSIS 组件。国内网络：

```bash
ELECTRON_MIRROR=https://npmmirror.com/mirrors/electron/ \
ELECTRON_BUILDER_BINARIES_MIRROR=https://npmmirror.com/mirrors/electron-builder-binaries/ \
npm run dist
```

产物为 `dist/MOYU-MINI-<版本>-setup.exe`（安装包）与 `dist/MOYU-MINI-<版本>-portable.exe`（免安装）。

## 架构

代码按进程分层：

| 目录 | 职责 |
| --- | --- |
| `src/main` | 主进程：窗口与隐身、标签管理、IPC、配置持久化、托盘、番茄/B 站适配、阅读器文件读取、音频设备判断 |
| `src/main/fanqie` | 番茄下载：下载器进程与 API、书籍 ID 解析、EPUB 解析、下载编排 |
| `src/preload` | 两套桥：`window.api` / `window.tutorialApi`（宿主页面）与 `window.readerApi`（阅读器） |
| `src/renderer` | 三个入口：宿主页面（chrome + `<webview>` 标签 + 设置/教程覆盖层）、空白起始页、TXT/EPUB 阅读器 |
| `src/shared` | IPC 频道、`AppState` / `AppConfig` 类型、尺寸与范围常量 |
| `sync-service` | 自建阅读进度同步服务：Spring Boot 3 + SQLite，同步码鉴权、增量拉取与 LWW 推送 |
| `android` | Android 原生阅读器：Kotlin + Jetpack Compose，本地阅读与跨设备进度同步 |

几个关键模块：

| 模块 | 作用 |
| --- | --- |
| `windowController.ts` | 无边框透明窗口、置顶、拖动、圆角裁剪、显隐 |
| `tabManager.ts` | 标签元数据与 `<webview>` guest 桥：挂载 guest、导航与标题事件、站点缩放、阅读器标签与后台节流 |
| `stealthWatcher.ts` | 每 50ms 轮询光标，移出 100ms 触发隐身，移回恢复 |
| `fanqieService.ts` / `pageScripts.ts` | 番茄 UA 切换与页面适配、B 站登录弹窗缩放、阅读器字号脚本 |
| `fanqie/downloadService.ts` | 下载器生命周期、任务进度、缓存与成品导出 |
| `fanqie/epubParser.ts` | EPUB spine 解析、正文清洗、TXT 派生 |
| `audioService.ts` | 耳机感知静音与安全输出设备 |
| `readerService.ts` | 本地 TXT/MD/LOG/EPUB 读取、分章与大小限制 |
| `updateService.ts` | 检查更新：GitHub Releases 主源、COS 兜底，下载与安装 |
| `store.ts` | `userData/config.json` 的读取、清洗、防抖与原子写入 |

EPUB 解析使用 `jszip`、`linkedom` 和 `sanitize-html`；它们在 `electron.vite.config.ts` 里被排除出 externalize，直接内联进主进程 bundle，所以安装包不需要额外携带这些 `node_modules`。

## 分支与发布

- `main`：稳定线，只接收发布合并，带 tag。
- `dev`：集成分支，保持可运行，没做完的功能不进 `dev`。
- `feature/*`、`fix/*`：按模块从 `dev` 切出的短分支，完成后 PR 回 `dev`，合并后删除。
- 发布：先合并 `dev → main`（发布 PR 用 merge commit，发布期间冻结 `dev`），在 `main` 上提交版本号并打 tag，再从 `main` 打包；运行 `npm run release:cos` 上传安装包并回写 `site/index.html`，部署 `site/`；最后把 `dev` 快进到 `main`，新分支从快进后的 `dev` 切。
- 功能/修复 PR 的 base 选 `dev`；发布 PR 是 `dev → main`。发布后不要把 `main` 合回 `dev`。

## 里程碑

- **M0 骨架（已完成）**：透明窗口、多标签、主题、托盘、配置持久化。
- **M2 本地阅读器（已完成）**：TXT/MD/LOG 分章与进度，EPUB 正文与基本排版，番茄离线下载与阅读标签恢复。
- **M4 打包（已完成）**：NSIS 安装包与免安装单文件。
- **M1 体验完善（待做）**：标签拖拽排序、快捷键、隐身延迟可调、站点 UA 覆盖。
- **M3 MC 独立小窗（待做）**：枚举外部窗口、置顶与缩放（koffi + user32）。
- **Android 阅读器 0.3.0（已完成）**：原生分页阅读、番茄书城下载与更新、在线字体库、文件关联打开、音量键翻页与跨设备进度同步，随 v0.2.0 发布。

## 已知限制

- Windows 端仅支持 Windows 11 x64；Android 端要求 Android 8.0+。
- 番茄小说、B 站等站点的页面结构和风控会变化，相关适配可能需要随站点更新；Android 书城依赖自建下载服务，字体库依赖 `moyu.liaoym.cloud`。
- 番茄离线下载只支持公开可读内容，VIP/登录书无法下载；需要单独准备 Tomato-Novel-Downloader 的 Windows 可执行文件。
- 免安装版不支持自动更新，需要手动下载新版本。
- EPUB 首版只渲染正文和基本排版，不显示封面与插图。
- 项目不附带任何账号、Cookie 或内容，使用时请遵守对应站点的用户协议。

## License

[MIT](./LICENSE)

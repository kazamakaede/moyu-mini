<p align="center">
  <img src="./build/icon.png" alt="MOYU-MINI" width="128" />
</p>

<h1 align="center">MOYU-MINI</h1>

<p align="center">
  摸鱼迷你窗 · 更轻、更隐身的桌面小窗浏览器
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
</p>

<p align="center">
  <a href="https://moyu.liaoym.cloud">
    <img src="./.github/assets/download-zh.svg" alt="下载 MOYU-MINI" />
  </a>
</p>

## 概述

moyu-mini 是 Windows 11 上的透明隐身小窗浏览器。它把网页、B 站、番茄小说和本地小说放进一个无边框、可置顶、可一键隐身的小窗口里：工作时贴在屏幕角落，鼠标移开就消失，移回来又出现。

窗口由单个宿主页面承载界面：网页标签和阅读器运行在宿主内的 `<webview>` 中，设置与教程是宿主里的覆盖层；程序常驻系统托盘，不占任务栏。隐身不是把窗口 `hide()`，而是把整窗透明度归零并开启鼠标穿透，因此没有系统窗口的显示/消失动画，也不会打断正在播放的网页媒体（触发隐身时会先暂停）。

除了浏览网页，它还内置 TXT/MD/LOG/EPUB 阅读器，并支持把番茄小说一键下载到本地离线阅读。v0.1.2 起支持耳机感知静音：没有连接耳机时默认静音，避免小窗突然外放；v0.1.3 起支持番茄离线下载与 EPUB 阅读；v0.1.4 起修复窗口尺寸记忆与启动恢复，并加入标签栏/工具栏平滑滚动和阅读切章动画；v0.1.5 起修复首次切换标签与托盘唤回时的闪烁；v0.1.6 起加入首次启动使用教程，主题默认浅色并支持跟随系统；v0.1.7 起加入检查更新，优先 GitHub Releases、COS 兜底；v0.1.8 起改为单合成面架构（`<webview>` 标签、设置/教程覆盖层），修复启动、设置、教程与本地小说加载时的闪屏，并移除标签栏加载小圆点；v0.1.9 起加入阅读器沉浸模式：从浏览器工具栏进入，隐藏顶部标签栏和浏览器工具栏，正文上移填满，支持 Esc 或左下角按钮退出；v0.2.0 起支持 Windows 与 Android 阅读进度同步，并新增 Android 原生阅读器（书城下载、在线字体、文件关联打开与音量键翻页）。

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
| Windows | Windows 11，x64 | NSIS 安装包、免安装单文件 |

项目目前只针对 Windows 11 开发和测试；其他平台没有验证过。

## Android 阅读器与进度同步

`android/` 是 Kotlin + Jetpack Compose 的 Android 原生阅读器（包名 `com.kazamakaede.moyureader`），支持导入 TXT/MD/LOG/EPUB、章节切换、字号/行距/主题和沉浸阅读；不包含广告或统计 SDK。

阅读进度以文件字节的 SHA-256（`bookId`）跨设备匹配。Windows 端在设置 → 阅读同步里生成同步码，Android 端在设置里填入同一个同步码；默认服务地址为 `https://moyu.liaoym.cloud`，nginx 将 `/api/` 反向代理到 `sync-service/`。服务端使用 Spring Boot 3 + SQLite，只保存阅读进度元数据，不保存书籍文件。

```bash
cd android
./gradlew assembleDebug
```

产物为 `android/app/build/outputs/apk/debug/app-debug.apk`。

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

## 已知限制

- 仅支持 Windows 11 x64。
- 番茄小说、B 站等站点的页面结构和风控会变化，相关适配可能需要随站点更新。
- 番茄离线下载只支持公开可读内容，VIP/登录书无法下载；需要单独准备 Tomato-Novel-Downloader 的 Windows 可执行文件。
- 免安装版不支持自动更新，需要手动下载新版本。
- EPUB 首版只渲染正文和基本排版，不显示封面与插图。
- 项目不附带任何账号、Cookie 或内容，使用时请遵守对应站点的用户协议。

## License

[MIT](./LICENSE)

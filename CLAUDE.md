# CLAUDE.md

moyu-mini（摸鱼迷你窗）：Windows 11 上的透明隐身小窗浏览器。Electron + electron-vite + Vue 3 + TypeScript，仅支持 Windows。

## 命令

```bash
npm run dev        # 开发（electron-vite，渲染层 HMR）
npm run build      # 构建到 out/
npm run typecheck  # tsc（node）+ vue-tsc（web）双端类型检查
npm run dist       # 打包 NSIS 安装包 + portable 单文件到 dist/
npm run dist:dir   # 只出免安装目录（调试打包用）
```

国内网络 Electron/NSIS 下载失败时加镜像：
`ELECTRON_MIRROR=https://npmmirror.com/mirrors/electron/ ELECTRON_BUILDER_BINARIES_MIRROR=https://npmmirror.com/mirrors/electron-builder-binaries/`

## 目录

- `src/main/` 主进程：`index.ts` 入口（单实例锁、广播 AppState）、`windowController.ts` 窗口/隐身/拖动、`tabManager.ts` 标签（WebContentsView）、`ipcHandlers.ts` 全部 IPC handler、`store.ts` 配置持久化、`stealthWatcher.ts` 光标轮询、`tray.ts` 托盘、`surface.ts` 窗口属性、`fanqieService.ts` 番茄 UA、`pageScripts.ts` 注入脚本、`readerService.ts` 文件读取、`media.ts` 暂停媒体脚本。
- `src/preload/` 两套桥：`index.ts` 暴露 `window.api`（主窗口），`reader.ts` 暴露 `window.readerApi`（阅读器）。
- `src/renderer/` 三个入口页面（electron.vite.config.ts 注册）：`index.html` 浏览器 chrome（TabStrip + Toolbar）、`start.html` 空白起始页、`reader.html` TXT 阅读器。
- `src/shared/` `ipc.ts` 频道常量、`types.ts` AppState/AppConfig/RendererApi 等、`constants.ts` 尺寸与范围常量。

## 架构要点

- **窗口**：无边框 + 透明 + `skipTaskbar`（任务栏不显示，靠托盘唤回）；`hasShadow: false`（阴影会勾出矩形轮廓）；四角圆角用 `win.setShape()` 逐行矩形裁剪（`windowController.ts` 的 `roundedRectRects`），网页是原生视图只能这么裁。
- **隐身**：不 `hide()` 窗口——透明度归零 + `setIgnoreMouseEvents(true)`，避免系统窗口出现/消失动画；`StealthWatcher` 每 50ms 轮询光标，移出 100ms 触发，移回原矩形恢复，触发时先 `tabs.pauseMedia()`。隐身状态下 `isCursorInsideWindow` 恒 false，恢复走 `checkVanishHover`。
- **标签**：每标签一个 `WebContentsView`（`partition: 'persist:moyu'`），只有活动标签 `addChildView` 到窗口，切换即换挂载；视图区域顶部留 `CHROME_HEIGHT`(76px)。新窗口链接（`setWindowOpenHandler`）转为应用内新标签。
- **窗口拖动**：不用 `-webkit-app-region`，TabStrip 用 mousedown 后调 `startWindowDrag`，主进程 16ms 轮询光标 + `setBounds` 移动；**每帧显式锁定 width/height**——只 `setPosition` 在非整数 DPI 下会把窗口逐帧放大。
- **配置**：`userData/config.json`，300ms 防抖 + `.tmp` 原子替换；读取时 `sanitize` 全部字段（clamp、过滤非 http(s) 标签、进度最多 200 条）。
- **状态流**：主进程是唯一事实源，任何变更 `broadcast()` 发 `app:state-changed`，渲染层只渲染；渲染层操作全部走 IPC。
- **起始页与网页背景**：空 URL 的标签加载 `start.html`（深色空白页），主题经 query 传给页面；网页标签按正常浏览器显示自带背景，视图用主题色打底，避免加载首帧透出桌面。

## 番茄小说 / B 站适配（pageScripts + fanqieService）

- UA 按 URL 区分：`fanqienovel.com` 默认桌面 UA（书架/书城），`/reader/` 页面用手机 UA（与手机端同权益）；只作用于 `persist:moyu` 分区。
- `fixFanqieUrl`：书架/首页自动补 `force_mobile=0` 强制桌面版。
- `FANQIE_FIT_SCRIPT`：非阅读页按 `innerWidth / scrollWidth` 设 `body.zoom`（书架下限 0.05），阅读页 zoom 固定 1（本身响应式）。
- `FANQIE_READER_FONT_SCRIPT`：阅读页注入右侧 A−/A+ 悬浮按钮和自定义字号滑杆（接管站点 `.font-setting-range`），字号存 `localStorage.muye_reader_font`。
- `LOGIN_FIT_SCRIPT`：B 站登录弹窗按窗口尺寸 `transform: scale()` 等比缩放，防止小窗里按钮被裁。

## 阅读器（TXT/MD/LOG）

- 主进程读取文件（≤30MB），字节经 IPC 传给 reader 页；`decodeTxt` 先 UTF-8（fatal）再 GBK 兜底。
- `splitChapters` 正则识别「第N章/序章/楔子/Chapter N」等，无匹配则整篇一章；标题行 ≤80 字。
- 阅读进度按文件路径存 `readerProgress`（章节 + 章节内滚动比例），滚动 500ms 防抖保存；字号/行距全局持久化（12–32px、1.2–2.4）。
- 左右方向键/PageUp/PageDown 切章。

## 改代码时的约定

- 新增 IPC：`shared/ipc.ts` 加频道 → `preload/*.ts` 暴露方法 → `shared/types.ts` 补接口 → `main/ipcHandlers.ts` 注册 handler，四处同步。
- 主进程不直接操作 DOM/窗口外观以外的东西；渲染层不直接读写文件，全走 IPC。
- 打包配置在 `package.json` 的 `build` 字段，图标 `build/icon.ico`，产物名 `MOYU-MINI-<版本>-{setup,portable}.exe`。
- 开发态可用 `__moyuDebug`（`globalThis`，仅非打包）在 DevTools 里访问 controller/tabs/watcher。

## 分支与发布

- `main`：稳定线，只接收发布合并，带 tag。
- `dev`：集成分支，两人共同的集成点；始终保持可运行，没做完的功能不进 `dev`。
- 子分支：按模块从 `dev` 切，如 `dev-tabs`、`dev-reader`、`dev-fanqie`、`dev-stealth`、`dev-packaging`（或 `feat/xxx`、`fix/xxx`）；短命，完成后 PR 回 `dev`，合并后删除。
- 不做按人划分的长期子分支，一律按模块/功能切短分支。
- **PR 的 base 必须选 `dev`**，功能/修复分支不要合到 `main`；`main` 只接收阶段性的 `dev → main` 发布合并。
- 合并前先把 `dev` 合进自己的子分支解决冲突（尤其是 `tabManager.ts`、`styles.css` 这类共用文件）。
- 发布：`dev → main` 合并、打 tag（如 `v0.1.1`）、从 `main` 打包；紧急修复从 `main` 切 `fix/xxx`，修完同时合回 `main` 和 `dev`。
- 打包/升版本只在用户明确提出时进行；开发期代码可以提交并推送到远程功能分支。

## 里程碑

- M0 骨架、M2 TXT 阅读器、M4 打包已完成；M1（快捷键、隐身延迟可调、UA 覆盖）与 M2 的 EPUB、M3 的 MC 独立小窗（koffi + user32 枚举窗口）未做。

# CLAUDE.md

moyu-mini（摸鱼迷你窗）：Windows 11 上的透明隐身小窗浏览器，支持网页、番茄小说离线下载和本地 TXT/EPUB 阅读。Electron + electron-vite + Vue 3 + TypeScript，仅支持 Windows。

## 命令

```bash
npm run dev        # 开发（electron-vite，渲染层 HMR；主进程改动会自动重启）
npm run build      # 构建到 out/
npm run typecheck  # tsc（node）+ vue-tsc（web）双端类型检查
npm run dist       # 打包 NSIS 安装包 + portable 单文件到 dist/
npm run dist:dir   # 只出免安装目录（调试打包用）
npm run release:cos # 上传安装包/更新清单到 COS 和 GitHub Release，并回写 site/index.html（需要 .env）
npm run release:android # 只通过 SSH 上传 Android APK 与自更新清单到服务器 moyu.liaoym.cloud，不发 GitHub Release
cd sync-service && mvn -q -DskipTests package   # 构建进度同步服务 jar
cd android && ./gradlew.bat assembleDebug      # 构建 Android debug APK（测试用 testDebugUnitTest）
```

国内网络 Electron/NSIS 下载失败时加镜像：
`ELECTRON_MIRROR=https://npmmirror.com/mirrors/electron/ ELECTRON_BUILDER_BINARIES_MIRROR=https://npmmirror.com/mirrors/electron-builder-binaries/`

## 目录

- `src/main/` 主进程：`index.ts` 入口（单实例锁、广播 AppState、恢复阅读标签）、`windowController.ts` 窗口/隐身/圆角/显隐、`nativeWindow.ts` 物理像素窗口矩形（koffi/user32）、`tabManager.ts` 标签元数据与 webview guest 桥、`ipcHandlers.ts` 全部 IPC handler、`store.ts` 配置持久化、`stealthWatcher.ts` 光标轮询、`tray.ts` 托盘、`surface.ts` 窗口属性、`fanqieService.ts` 番茄 UA、`pageScripts.ts` 注入脚本、`readerService.ts` 本地书籍读取、`audioService.ts` 耳机感知静音、`media.ts` 暂停媒体脚本、`updateService.ts` 检查/下载/安装更新。
- `src/main/fanqie/` 番茄离线下载：`downloaderProcess.ts` 拉起/停止下载器、`downloaderApi.ts` HTTP 客户端、`bookResolver.ts` 当前书识别、`epubParser.ts` EPUB 解析与 TXT 派生、`downloadService.ts` 任务状态机与成品导出。
- `src/preload/` 两套桥：`index.ts` 暴露 `window.api` 和 `window.tutorialApi`（宿主页面），`reader.ts` 暴露 `window.readerApi`（阅读器）。
- `src/renderer/` 三个入口页面（electron.vite.config.ts 注册）：`index.html` 宿主页面（chrome + `<webview>` 标签 + 设置/教程覆盖层）、`start.html` 空白起始页、`reader.html` TXT/EPUB 阅读器；设置和教程是宿主里的 Vue 组件，不再是独立入口。
- `src/shared/` `ipc.ts` 频道常量、`types.ts` AppState/AppConfig/RendererApi 等、`constants.ts` 尺寸与范围常量。
- `site/` 官网静态页（moyu.liaoym.cloud），纯 HTML/CSS/JS，部署在轻量服务器 `/var/www/moyu`；安装包存放在 COS 桶 `moyu-mini-1456579384` 的 `moyu-mini/<版本>/` 下，`npm run release:cos` 负责上传并回写下载链接、SHA256、大小和版本参数。
- `scripts/publish-cos.mjs` 发布脚本：读 `package.json` 版本，计算 SHA256，上传 `dist/` 产物到 COS，最后上传改写路径后的 `latest.yml` 到 COS，并把原版 `latest.yml` 上传到 GitHub Release，回写 `site/index.html`；COS 密钥从 `.env` 读取，`.env` 不入库。`scripts/publish-android.mjs`（`npm run release:android`）独立发布 Android：读 `build.gradle.kts` 版本，通过 SSH 上传 APK 到服务器 `/var/www/moyu/android/<版本>/MOYU-Reader-<版本>.apk` 并最后原子覆盖 `/var/www/moyu/android/latest.json`（线上 `versionCode` 不高于本地时中止）；`notes` 取自 `android/CHANGELOG.md` 当前版本段落（每条 `- ` 一行）；App 内自更新读取 `https://moyu.liaoym.cloud/android/latest.json`，校验大小与 SHA-256 后调系统安装器。官网 Android 下载链接使用服务器直链，GitHub Release 也应至少包含当前支持自更新的 APK。
- `sync-service/` 阅读进度同步服务：Spring Boot 3 + SQLite，`POST /api/v1/spaces` 生成同步码，`GET/PUT /api/v1/progress` 增量拉取与 LWW 推送；线上域名为 `https://moyu.liaoym.cloud`（nginx `/api/` 反代到服务器 127.0.0.1:18787），systemd 单元 `moyu-sync.service`，数据库 `/var/lib/moyu-sync/sync.db`。
- `android/` Android 原生阅读器：Kotlin + Jetpack Compose，包名 `com.kazamakaede.moyureader`；`data/` 下为 TXT/EPUB 解析与书指纹、SQLite 本地库、同步客户端、书城客户端与下载管理；`ui/` 下为书架、书城、阅读器和设置。底部 Tab 为书架/书城；书城通过服务器上的 Tomato-Novel-Downloader Web 服务（`https://moyu.liaoym.cloud/tomato/`，systemd `moyu-tomato.service`，密码在 `/etc/moyu-tomato.env`，App 书城设置中填写）搜索、下载 EPUB，并解析 `fanqienovel.com/rank` 榜单前 10 的 book_id 再用预览接口补全信息。测试用 `./gradlew.bat testDebugUnitTest`，产物 `app/build/outputs/apk/debug/app-debug.apk`。

## 架构要点

- **窗口**：无边框 + 透明 + `skipTaskbar`（任务栏不显示，靠托盘唤回）；`hasShadow: false`（阴影会勾出矩形轮廓）；四角圆角由 DWM 按窗口实际 DPI 渲染（`roundedCorners.ts`）。窗口矩形以物理像素保存（`nativeWindow.ts` 的 `GetWindowRect`/`SetWindowPos`），启动和隐身恢复时精确还原；Electron 的构造函数把尺寸当内容区、`setBounds`/`getBounds` 又会做 DIP 往返取整，在高 DPI 下会逐次漂移，不要用它保存窗口矩形。
- **窗口拖动**：工具栏和标签栏空白处用 `-webkit-app-region: drag`；标签按钮、地址栏和图标是 `no-drag`。标签只负责点击，不再用 mousedown + 主进程轮询手动拖动，避免透明窗口下卡顿。标签栏用一个铺满的 `.drag-layer` 保证空白处可拖。
- **隐身**：不 `hide()` 窗口——透明度归零 + `setIgnoreMouseEvents(true)`，避免系统窗口出现/消失动画；`StealthWatcher` 每 50ms 轮询光标，移出 100ms 触发，移回原矩形恢复，触发时先 `tabs.pauseMedia()`。隐身状态下 `isCursorInsideWindow` 恒 false，恢复走 `checkVanishHover`。
- **标签与单合成面**：窗口只保留一个宿主 renderer（`index.html`）。网页标签和阅读器是宿主 DOM 里的 `<webview>`（网页 `partition: 'persist:moyu'`，阅读器带 `reader.js` preload）；渲染层在 `dom-ready` 通过 `tab:register-view` 上报 guest webContents id，主进程 `TabManager.attachView` 校验 `hostWebContents` 后挂导航/标题/加载事件、注入脚本并加载 URL；`will-attach-webview` 只允许 reader preload，强制关闭 nodeIntegration、开启 contextIsolation，网页 guest 沙箱化。切换标签只切换 `.tab-view.active` 的可见性；设置和教程是宿主内的 Vue 覆盖层（CSS `@scope` 隔离），不再创建 `WebContentsView` 或独立页面。首次激活后开启 guest 的后台节流，切走或托盘隐藏时降低占用。新窗口链接（`setWindowOpenHandler`）转为应用内新标签。窗口关闭只隐藏到托盘；最小化按钮及其 IPC 已移除。
- **配置**：`userData/config.json`，300ms 防抖 + `.tmp` 原子替换；读取时 `sanitize` 全部字段（clamp、过滤非 http(s) 标签、进度最多 200 条、阅读标签最多 20 条、书名映射最多 300 条）。
- **状态流**：主进程是唯一事实源，任何变更 `broadcast()` 发 `app:state-changed`，渲染层只渲染；渲染层操作全部走 IPC。标签初始化完成前 `broadcast()` 不持久化标签，避免教程打开时写入空列表。
- **阅读进度同步**：桌面端以文件字节 SHA-256 作为 `bookId`，本地进度存 `readerBookProgress`；`syncService.ts` 负责创建同步码、拉取（`since` 增量）、写入后 1.5s 防抖推送和 5 分钟轮询。服务端与客户端都按 `updatedAt`（相同按 `deviceId`）LWW 合并，同步码只存主进程配置，不进入渲染层 AppState。Android 使用同一协议和同一 `bookId` 算法。
- **起始页与背景**：空 URL 的标签加载 `start.html`，主题经 query 传给页面；`index.html` 有内容区主题色背板（`#boot-backboard` 和 `.tab-view` 背景），webview guest 首帧未画出来时显示主题色，不露桌面。`reader.html` / `start.html` 在 `<head>` 用阻塞的 `theme-init.js` 在首帧前应用主题；宿主在 `state` 渲染后双 rAF 发 `app:ui-ready`，主进程等它就绪后再 `revealFromStartup()`。
- **检查更新**：安装版（NSIS）用 `electron-updater` 的 generic provider，优先读 GitHub Release 的 `latest.yml`（`/releases/latest/download/`）；启动时探测 GitHub，失败或缺清单时切到 COS 根路径的 `latest.yml`，GitHub 下载失败也会切 COS。启动 5 秒后静默检查一次、之后每 6 小时一次；发现新版本在工具栏设置图标显示红点，设置页可手动下载、重启安装；开启自动更新后在后台下载、退出应用时静默安装。portable 只检查不安装，开发模式不检查。electron-updater 通过 `externalizeDepsPlugin` 的 `exclude` 打进主进程 bundle（`build.files` 只带 koffi）。

## 工具栏与标签栏

- 工具栏分 `.toolbar-main`（后退/前进/刷新/地址栏，固定）和 `.toolbar-extra`（声音、番茄下载、快捷入口、设置、隐身、置顶），只有 extra 区横向滚动；滚动条隐藏，滚轮上下/触控板左右都转成横向滚动，并通过 `utils/smoothScroll.ts` 做 rAF 缓动（标签栏同样）。
- `.toolbar-extra` 必须保持 `-webkit-app-region: no-drag`，否则按钮间隙属于拖动区，滚轮收不到事件。
- 标签栏 `.drag-layer` 铺满整条，标签和按钮在上层；`.spacer` 至少保留 36px 作为拖动区，标签多了只滚动标签容器。
- 下载面板 `FanqieDownloadPanel.vue` 固定在顶部，状态来自 `AppState.fanqieDownload`；错误可点“详情”弹原生对话框看完整信息。

## 番茄小说 / B 站适配（pageScripts + fanqieService）

- UA 按 URL 区分：`fanqienovel.com` 默认桌面 UA（书架/书城），`/reader/` 页面用手机 UA（与手机端同权益）；只作用于 `persist:moyu` 分区。
- `fixFanqieUrl`：书架/首页自动补 `force_mobile=0` 强制桌面版。
- `FANQIE_FIT_SCRIPT`：非阅读页按 `innerWidth / scrollWidth` 设 `body.zoom`（书架下限 0.05），阅读页 zoom 固定 1（本身响应式）。
- `FANQIE_READER_FONT_SCRIPT`：阅读页注入右侧 A−/A+ 悬浮按钮和自定义字号滑杆（接管站点 `.font-setting-range`），字号存 `localStorage.muye_reader_font`。
- `LOGIN_FIT_SCRIPT`：B 站登录弹窗按窗口尺寸 `transform: scale()` 等比缩放，防止小窗里按钮被裁。

## 番茄离线阅读

- 用户需在设置里选择 `TomatoNovelDownloader.exe`；应用不打包、不自动下载这个第三方可执行文件。
- `downloaderProcess.ts` 用随机空闲端口 + 随机密码把 exe 拉成 `--server`，密码只走 `TOMATO_WEB_PASSWORD` env；轮询 `/api/status` 就绪。下载器的 `save_path` 固定为 `userData/fanqie-cache`，`save_path` 是启动时快照，变更后需重启子进程。
- 所有 HTTP 请求从主进程发（renderer 的 `file://` Origin 会被下载器拒绝），统一带 `x-tomato-password`。同一时刻只允许一个任务，429 时不要重复创建。
- 任务完成不返回文件路径：用 `/api/library` 的 `rel_path` + `status.save_dir` 定位，失败时按下载器书名/原书名在缓存目录递归查找；下载器的库索引经常为空，必须有文件系统兜底。
- 格式通过 `POST /api/config` 的 `novel_format` 设置；“两种都要”只下载 EPUB，再用 `epubParser` 派生 TXT。下载完成后把成品复制到 `fanqieSaveDir`，命名为 `preview.original_book_name`（页面原书名），并写入 `readerTitles` 映射，保证重新导入 EPUB 时也显示原书名。
- `bookResolver` 从 `/page/{id}`、`__NEXT_DATA__`、DOM 和短链解析 book_id；识别失败时提示打开详情页，不猜书名。
- 只支持公开可读内容，VIP/登录书会失败；EPUB 首版不渲染封面和插图。
- 退出时 `before-quit` 先 `await fanqieDownload.shutdown()`（取消任务 + `taskkill /PID <pid> /T /F`），再放行窗口关闭；不要阻塞退出。

## 阅读器（TXT/MD/LOG/EPUB）

- 主进程 `readerService.readBookFile` 读取文件：TXT/MD/LOG 限 30MB，EPUB 限 80MB；TXT 字节以独立 `Uint8Array` 经 IPC 传给 reader 页，避免 Buffer 池化导致乱码。`decodeTxt` 先 UTF-8（fatal），再 GB18030、GBK 兜底。
- `epubParser.parseEpub`：`container.xml → OPF manifest/spine → XHTML`，用 `jszip` + `linkedom` + `sanitize-html`；正文白名单保留段落/标题/粗斜体/引用/列表，去掉图片、链接、脚本和事件属性；章节标题从正文首个 `h1–h3` 提取并从 HTML 去掉，避免双标题。解析裸片段时必须套一层根容器，否则 `linkedom` 只保留第一个元素（曾导致派生 TXT 只剩每章第一段）。
- `splitChapters` 正则识别「第N章/序章/楔子/Chapter N」等，无匹配则整篇一章；标题行 ≤80 字。
- 阅读进度按文件路径存 `readerProgress`（章节 + 章节内滚动比例），滚动 500ms 防抖保存；字号/行距全局持久化（12–32px、1.2–2.4）。
- `readerTabs` 保存本地阅读标签的路径和标题；启动时若上次停在阅读器，先创建带 `pending` 占位的阅读标签并显示窗口，EPUB 解析完成后通过 `reader:data-changed` 填充，网页标签在后台恢复但不激活；文件缺失则显示错误章节。`readerTitles` 保存下载成品的显示书名，重新导入时覆盖 EPUB 内部元数据标题。
- 左右方向键/PageUp/PageDown 切章；切章时正文按方向滑入（220ms，`prefers-reduced-motion` 下禁用），内容区 `overflow-x: hidden` 避免动画时闪横向滚动条。
- 沉浸阅读：仅当前激活标签为阅读器时浏览器工具栏显示“沉浸阅读”全屏图标；主进程用 `readerImmersive` 状态和 `reader:set-immersive` / `reader:immersive-changed` 同步宿主与阅读器。进入后宿主 `.app` 上滑隐藏、`.content` 从 `top: 76px` 过渡到 `0`，顶部保留 8px 拖拽条；阅读器左下角页边距显示图标退出按钮，`Esc` 亦可退出；切换标签、打开设置/教程时自动退出。

## 改代码时的约定

- 新增 IPC：`shared/ipc.ts` 加频道 → `preload/*.ts` 暴露方法 → `shared/types.ts` 补接口 → `main/ipcHandlers.ts` 注册 handler，四处同步。
- 主进程不直接操作 DOM/窗口外观以外的东西；渲染层不直接读写文件，全走 IPC。
- 打包配置在 `package.json` 的 `build` 字段，图标 `build/icon.ico`，产物名 `MOYU-MINI-<版本>-{setup,portable}.exe`。
- `jszip`、`linkedom`、`sanitize-html` 通过 `electron.vite.config.ts` 的 `externalizeDepsPlugin({ exclude: [...] })` 内联进主进程 bundle，不要把它们的 node_modules 加进 `build.files`。
- 开发态可用 `__moyuDebug`（`globalThis`，仅非打包）在 DevTools 里访问 controller/tabs/audio/fanqieDownload/watcher。

## 分支与发布

- `main`：稳定线，只接收发布合并，带 tag。
- `dev`：集成分支，两人共同的集成点；始终保持可运行，没做完的功能不进 `dev`。
- 子分支：按模块从 `dev` 切，如 `feature/fanqie-offline`、`fix/xxx`；短命，完成后 PR 回 `dev`，合并后删除。
- 不做按人划分的长期子分支，一律按模块/功能切短分支。
- **功能/修复 PR 的 base 选 `dev`**；发布 PR 是 `dev → main`（base `main`），`main` 不直接接收功能分支。
- 合并前先把 `dev` 合进自己的子分支解决冲突（尤其是 `tabManager.ts`、`styles.css` 这类共用文件）。
- **发布流程（0.1.2 流程）**：
  1. 开 `dev → main` 的 PR 并合并；**必须用 Create a merge commit**，不要 squash/rebase，否则 `dev` 的提交不在 `main` 历史里，后面无法快进；
  2. 在 `main` 上提交 `Bump version to x.y.z`（package.json / lock、README.md / README.en.md、CLAUDE），在该提交上打 tag `vx.y.z`，从 `main` 打包；创建 GitHub Release（保持 draft），上传安装包、番茄下载器、许可证和 SHA256SUMS，先不要发布；
  3. 运行 `npm run release:cos` 上传安装包和改写路径后的 `latest.yml` 到 COS，并把原版 `latest.yml` 传到 GitHub Release；确认资产齐全后发布 Release，再回写 `site/index.html`、提交站点更新并把 `site/` 部署到 `/var/www/moyu`；
  4. `git checkout dev && git merge --ff-only main`，把 `dev` 快进到发布提交；
  5. 新功能/修复分支从快进后的 `dev` 切。
- **发布期间冻结 `dev`**：从发布 PR 合并到 `dev` 快进完成之间不要再提交，否则 `git merge --ff-only main` 会失败，只能把 `main` 合回 `dev`。
- **发布后不要把 `main` 合回 `dev`**（会产生回合并/交叉历史），`dev` 只能快进到 `main`。紧急修复从 `main` 切 `fix/xxx`，修完合回 `main`；若 `dev` 上有未发布提交无法快进，再把 `main` 合并进 `dev`。
- 打包/升版本只在用户明确提出时进行；开发期代码可以提交并推送到远程功能分支。

## 里程碑

- M0 骨架、M2 本地阅读器（TXT/MD/LOG + EPUB 正文）、M4 打包已完成；番茄离线下载与阅读标签恢复随 v0.1.3 完成，窗口尺寸记忆、阅读器优先恢复、平滑滚动与切章动画随 v0.1.4 完成，首次切换标签与托盘唤回的闪烁修复随 v0.1.5 完成，首次启动使用教程与跟随系统主题随 v0.1.6 完成，检查更新（GitHub 主源、COS 兜底）随 v0.1.7 完成，单合成面架构（`<webview>` 标签、设置/教程覆盖层）与闪屏修复随 v0.1.8 完成，阅读器沉浸模式随 v0.1.9 完成，Windows 与 Android 阅读进度同步及 Android 原生阅读器（0.3.0）随 v0.2.0 完成；桌面端阅读器同步热更新与 EPUB 章节索引对齐随 v0.2.1 完成。
- M1（标签拖拽排序、快捷键、隐身延迟可调、UA 覆盖）与 M3 的 MC 独立小窗（koffi + user32 枚举窗口）未做；EPUB 封面/插图、下载器内置分发也暂未做。

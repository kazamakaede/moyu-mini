# 摸鱼阅读（Android）

Kotlin + Jetpack Compose 的简洁无广告阅读器，支持 TXT / MD / LOG / EPUB、跨设备阅读进度同步与番茄书城（榜单、搜索、下载到本地书架）。

## 构建

```bash
./gradlew assembleDebug
./gradlew assembleRelease
```

Debug 产物：`app/build/outputs/apk/debug/app-debug.apk`。

Release 产物：`app/build/outputs/apk/release/app-release.apk`。正式包使用本地 release 签名；签名配置位于 `keystore.properties` 与 `signing/moyu-reader-release.jks`（均不入库，请自行备份，丢失后无法覆盖安装升级）。release 版本禁止明文 HTTP，同步默认走 HTTPS。

需要 JDK 17 与 Android SDK（`compileSdk 35`）；本地 `local.properties` 中的 `sdk.dir` 指向本机 SDK，该文件不入库。

## 发布与自更新

Android 端通过服务器直链作为独立更新源，不需要发 GitHub Release：

1. 修改 `app/build.gradle.kts` 的 `versionCode` 与 `versionName`（`versionCode` 必须递增），并在 `CHANGELOG.md` 写当前版本段落。
2. 运行 `./gradlew assembleRelease`。
3. 在仓库根目录运行 `npm run release:android`：脚本会把 `app/build/outputs/apk/release/app-release.apk` 复制为 `android/dist/MOYU-Reader-<版本>.apk`，通过 SSH 上传到服务器 `/var/www/moyu/android/<版本>/MOYU-Reader-<版本>.apk`（先传 APK 并校验 SHA-256，最后原子覆盖 `/var/www/moyu/android/latest.json`）。

App 内「设置 → 应用更新」读取 `https://moyu.liaoym.cloud/android/latest.json`，按 `versionCode` 比较版本；启动时也会静默检查并在发现新版本时弹提示。下载的 APK 会校验大小与 SHA-256，安装时通过 `PackageInstaller` 调起系统确认框（首次需允许「安装未知应用」），失败时可改用系统安装器打开。清单上传前会检查线上 `versionCode`，低于或等于线上版本时脚本会中止。

更新日志维护在 `CHANGELOG.md`：每版一个 `## <versionName>` 段落，每条说明以 `- ` 开头；`npm run release:android` 会自动把当前版本段落提取为 `latest.json` 的 `notes` 数组，App 的新版本提示抽屉会展示这些内容。GitHub Release 与官网 Android 下载链接也应指向当前支持自更新的 APK（官网使用服务器直链）。

## 测试

```bash
./gradlew testDebugUnitTest
```

覆盖 TXT 解码与章节切分、EPUB 元数据与章节解析（含导航目录/简介页过滤）、SHA-256 书指纹（与桌面端一致）、同步 LWW 冲突规则、连载更新判断与字体存储逻辑。

## 阅读器

- 左右翻页的分页阅读：点按左右 1/3 翻页、中间显隐工具栏；音量下 = 下一页，音量上 = 上一页（阅读器内不改变系统音量）。
- 顶部右侧喇叭按钮打开「听书与自动阅读」抽屉：听书使用系统 TTS 朗读当前页并自动翻页（支持 0.8×–1.5× 语速），自动阅读按 5/10/15/30 秒定时翻页；两者互斥，关闭抽屉后继续，退出阅读器停止。听书通过媒体会话 + 前台服务提供通知栏/锁屏控制（上一页/暂停/下一页/停止），系统媒体灵动岛（如小米 HyperOS 焦点通知）可接管显示；首次使用会请求通知权限。
- 每页顶部显示章节标题，章节首页显示「第 N 章 · 共 M 章」和标题；适配挖孔屏顶部安全区；字号 12–32、行距 1.4–2.0、浅色/深色/跟随系统。
- 字体：系统宋体/黑体 + 在线开源字体库（`https://moyu.liaoym.cloud/fonts/`，霞鹜文楷、朱雀仿宋、思源黑体、悠哉字体、得意黑，均为 OFL 1.1，按需下载离线缓存）+ 本地 TTF/OTF/TTC 导入与删除。
- 文件关联：系统「用其他应用打开」支持 TXT/EPUB，文件复制到 `files/imported/` 后直接进入阅读器；重复打开同一文件复用原记录与进度。
- EPUB 解析会跳过导航目录与「简介/目录/版权」等附加页，只保留正文章节，使本地章节数与书城一致。

## 目录

- `app/src/main/java/com/kazamakaede/moyureader/data/`：TXT/EPUB 解析、书指纹、SQLite 本地库、同步客户端、书城客户端、连载更新管理、字体存储与下载管理
- `app/src/main/java/com/kazamakaede/moyureader/ui/`：书架、书城、分页阅读器、设置、主题与通用组件
- `app/src/test/`：JVM 单元测试

## 书城

底部 Tab「书架 / 书城」。书城首屏解析番茄官网排行榜（男频/女频 × 阅读榜/新书榜前 10），书名、封面、简介等信息由下载器预览接口补全；顶部搜索调用下载器搜索接口。详情页可一键下载 EPUB，完成后自动保存到本机 `files/downloads/` 并加入书架。榜单和封面按 30 分钟缓存并在启动后后台预加载；在书架或书城详情中可检查连载书更新，有新章节时封面显示「更新」角标，更新时重新下载整本 EPUB 并按章节标题迁移进度。

下载服务为第三方 [Tomato-Novel-Downloader](https://github.com/zhongbai2333/Tomato-Novel-Downloader) 的 Web 模式，部署在 `https://moyu.liaoym.cloud/tomato/`（systemd `moyu-tomato.service`，监听 `127.0.0.1:18788`，nginx `/tomato/` 反代，密码在服务器 `/etc/moyu-tomato.env`）。首次使用在书城右上角设置里填写访问密码并「保存并连接」；只支持公开可读内容，VIP/登录书无法下载。

## 同步

默认同步服务地址 `https://moyu.liaoym.cloud`（`/api/` 反代到 `sync-service/`）。在 Windows 端设置 → 阅读同步生成同步码，在 Android 设置里填入同一个同步码即可。书籍按文件内容 SHA-256 匹配，两端需要是同一本书文件；第一版只同步阅读进度，不保存书籍文件，也不做广告或统计分析。

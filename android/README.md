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

## 测试

```bash
./gradlew testDebugUnitTest
```

覆盖 TXT 解码与章节切分、EPUB 元数据与章节解析、SHA-256 书指纹（与桌面端一致）和同步 LWW 冲突规则。

## 目录

- `app/src/main/java/com/kazamakaede/moyureader/data/`：TXT/EPUB 解析、书指纹、SQLite 本地库、同步客户端、书城客户端与下载管理
- `app/src/main/java/com/kazamakaede/moyureader/ui/`：书架、书城、阅读器、设置和主题
- `app/src/test/`：JVM 单元测试

## 书城

底部 Tab「书架 / 书城」。书城首屏解析番茄官网排行榜（女频/男频 × 阅读榜/新书榜前 10），书名、封面、简介等信息由下载器预览接口补全；顶部搜索调用下载器搜索接口。详情页可一键下载 EPUB，完成后自动保存到本机 `files/downloads/` 并加入书架。

下载服务为第三方 [Tomato-Novel-Downloader](https://github.com/zhongbai2333/Tomato-Novel-Downloader) 的 Web 模式，部署在 `https://moyu.liaoym.cloud/tomato/`（systemd `moyu-tomato.service`，监听 `127.0.0.1:18788`，nginx `/tomato/` 反代，密码在服务器 `/etc/moyu-tomato.env`）。首次使用在书城右上角设置里填写访问密码并「保存并连接」；只支持公开可读内容，VIP/登录书无法下载。

## 同步

默认同步服务地址 `https://moyu.liaoym.cloud`（`/api/` 反代到 `sync-service/`）。在 Windows 端设置 → 阅读同步生成同步码，在 Android 设置里填入同一个同步码即可。书籍按文件内容 SHA-256 匹配，两端需要是同一本书文件；第一版只同步阅读进度，不保存书籍文件，也不做广告或统计分析。

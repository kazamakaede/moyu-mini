# 摸鱼迷你窗（moyu-mini）

Windows 11 上的透明隐身小窗浏览器：浏览器看 B 站、小黑盒、番茄小说；本地看小说（里程碑 M2）；MC 作为独立小窗管理（里程碑 M3）。

## 开发

```bash
npm install
npm run dev
```

> 国内网络如果 Electron 二进制下载失败，先设置镜像再重试：
> `ELECTRON_MIRROR=https://npmmirror.com/mirrors/electron/ npm install`

## 构建

```bash
npm run build
```

打包（NSIS 安装包 + 免安装单文件，输出到 `dist/`）：

```bash
npm run dist
```

只生成免安装目录（调试打包结果用）：

```bash
npm run dist:dir
```

> 首次打包会下载 Electron 与 NSIS 组件。国内网络先设置镜像再打包：
> `ELECTRON_MIRROR=https://npmmirror.com/mirrors/electron/ ELECTRON_BUILDER_BINARIES_MIRROR=https://npmmirror.com/mirrors/electron-builder-binaries/ npm run dist`
>
> 产物：`dist/MOYU-MINI-<版本>-setup.exe`（安装包）与 `dist/MOYU-MINI-<版本>-portable.exe`（免安装）。
> 应用图标在 `build/icon.ico`，打包配置在 `package.json` 的 `build` 字段。

## 已实现（M0 骨架）

- 无边框透明窗口，基础多标签
- 窗口四角圆角，与标签栏一致
- 深色 / 浅色主题（齿轮设置里切换，标签栏、工具栏、起始页、阅读器同步）
- 空白起始页：启动或新建标签时显示深色空白页，输入网址开始
- 番茄小说：工具栏番茄图标直接打开官方书架；自动补 `force_mobile=0` 走桌面版，正文阅读页自动切手机版（与手机端同权益），书架/书城按窗口宽度自适应缩放
- 地址栏导航、前进 / 后退 / 刷新
- 整窗透明度 5%–100%
- 置顶（默认开启）、最小化、关闭
- 本地 TXT 阅读器：打开 TXT/MD/LOG，自动分章、章节切换、按文件保存阅读进度、字号/行距调节（持久化）
- B 站登录弹窗会按窗口大小等比缩放，二维码与表单完整可见
- 程序图标常驻系统托盘（默认位于 Windows 的「隐藏的图标」区），任务栏不显示按钮；托盘菜单可显示窗口 / 退出
- 隐身开关：鼠标移开 100ms 后窗口透明度归零并鼠标穿透（不隐藏窗口，因此没有系统窗口动画），鼠标移回原位恢复；隐身时暂停网页媒体
- 配置持久化（窗口位置、透明度、置顶、隐身设置、标签页）

## 里程碑

- **M1 体验完善**：标签拖拽排序、快捷键、隐身延迟可调、站点 UA 覆盖
- **M2 本地阅读器（TXT 已完成）**：EPUB 支持待做
- **M3 MC 独立小窗**：枚举外部窗口、置顶与缩放（koffi + user32）；透明度先实测
- **M4 打包（已完成）**：electron-builder 生成 NSIS 安装包与免安装单文件

## 说明

- 仅支持 Windows 11。
- 技术栈：Electron + electron-vite + Vue 3 + TypeScript。

## License

MIT


# 智慧课本 · SmartTextbook

一个用 **Kotlin + Jetpack Compose + Material Design 3** 编写的电子教材浏览、下载与离线阅读 App。
教材目录来自**国家中小学智慧教育平台**（basic.smartedu.cn）的公开清单，内置一份快照，也可以在线更新后离线使用。

<p>
  <a href="https://github.com/bananas123go/SmartTextbook/actions/workflows/android.yml"><img alt="Build Debug APK" src="https://github.com/bananas123go/SmartTextbook/actions/workflows/android.yml/badge.svg"></a>
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-1.8.21-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Compose" src="https://img.shields.io/badge/Jetpack%20Compose-1.4.3-4285F4?logo=jetpackcompose&logoColor=white">
  <img alt="Material 3" src="https://img.shields.io/badge/Material%203-1.1.1-6750A4">
  <img alt="minSdk" src="https://img.shields.io/badge/minSdk-26-brightgreen">
  <img alt="License" src="https://img.shields.io/badge/license-MIT-blue">
</p>

> **免责声明**
> 本项目是第三方个人学习工具，与平台官方无关，不上架任何应用商店。
> 教材版权归原出版方所有，请遵守平台服务条款，仅用于个人学习，不要用于商业传播或大规模抓取。
> 项目不含任何账号数据；登录凭据只保存在你自己的设备上。

## 功能

- **教材库**：内置 2510 本电子教材，按学段（小学 / 初中 / 高中 / 特殊教育）、学科筛选，支持书名 / 学科 / 版本搜索。
- **在线更新目录**：从平台拉取最新清单（gzip 后约 1.5 MB），解析后写入本地缓存；更新失败保留旧目录，也可一键恢复内置快照。
- **账号登录**：App 内打开官方登录页，登录后读取本机凭据，下载时按平台客户端同样的规则签名，可下载需要登录的教材。凭据只保存在本机。
- **下载 PDF**：断点续传、暂停 / 继续 / 重试、实时进度与速度、「仅 WLAN 下载」。
- **离线阅读**：内置 PDF 阅读器（系统 `PdfRenderer`），左右翻页、双指缩放、底部进度条跳页，并记住上次读到的页；不依赖第三方阅读器，断网可用。
- **我的书架**：阅读、分享、另存为、用其他应用打开、删除，显示占用空间。
- **在线阅读**：内置 WebView 打开平台详情页，需要登录时可直接在 App 内完成。
- **Material 3**：动态取色（Android 12+）、浅色 / 深色 / 跟随系统、大圆角卡片与底部导航。

## 界面预览

> 以下为按应用实际 Material 3 配色与布局渲染的界面预览；真机截图欢迎 PR 替换。

<p align="center">
  <img src="docs/screenshots/1-library.png" width="48%" alt="教材库">
  <img src="docs/screenshots/2-detail.png" width="48%" alt="教材详情">
  <br>
  <img src="docs/screenshots/3-shelf.png" width="48%" alt="我的书架">
  <img src="docs/screenshots/4-settings.png" width="48%" alt="设置">
</p>

## 下载

- 最新版本：[Releases · v1.2](https://github.com/bananas123go/SmartTextbook/releases/latest)（debug 签名 APK，仅供个人学习）

## 构建

环境要求：JDK 17、Android SDK Platform 34、Build-Tools 34。

```bash
git clone https://github.com/<owner>/SmartTextbook.git
cd SmartTextbook
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

也可以直接用 **Android Studio** 或 **AndroidIDE（手机端）** 打开工程运行。

每次 push 到 `main`，GitHub Actions 会自动构建 Debug APK，可在 [Actions](https://github.com/bananas123go/SmartTextbook/actions) 页面的 Artifacts 下载。

- Gradle 8.1.1、AGP 8.0.0、Kotlin 1.8.21、Compose Compiler 1.4.7
- compileSdk / targetSdk 34，minSdk 26
- 依赖走阿里云 Maven 镜像（见 `settings.gradle`），国内网络也能同步

## 登录是怎么工作的

1. 设置 → 账号 → 登录（或顶栏「登录」），App 内加载官方登录页 `auth.smartedu.cn`，用你自己的账号登录。
2. 登录成功后点右上角「读取登录」。App 从页面 `localStorage` 读取平台 SDK 写入的 `access_token`、`mac_key`、`diff`，保存到本机 SharedPreferences。
3. 下载时按平台 Web 客户端的同一套规则生成 `X-ND-AUTH`：
   `HMAC-SHA256(mac_key, "{nonce}\nGET\n{path}\n{host}\n")` 的 Base64，再拼成 `MAC id="...",nonce="...",mac="..."`。
4. 凭据一般 7 天有效；过期后下载会提示「登录过期」，点一次「刷新登录凭据」重新读取即可。

不包含任何匿名绕过：只有你自己登录的账号能拿到对应资源的下载权限。凭据只存在本机，不会上传到任何服务器。

## 目录结构

```
app/src/main/
├── assets/catalog.json                  # 内置教材目录快照（2510 本）
├── java/com/example/smarttextbook/
│   ├── SmartTextbookApp.kt              # Application + AppContainer（手写依赖注入）
│   ├── MainActivity.kt                  # 入口，套主题
│   ├── data/
│   │   ├── Textbook.kt                  # 教材模型
│   │   ├── CatalogRepository.kt         # 内置 / 缓存目录解析
│   │   ├── CatalogUpdater.kt            # 在线更新目录
│   │   ├── AuthRepository.kt            # 凭据保存 + X-ND-AUTH 签名
│   │   ├── SmartEduApi.kt               # 详情接口 → PDF 地址
│   │   └── SettingsRepository.kt        # 设置持久化
│   ├── download/DownloadManager.kt      # 下载队列 / 断点续传 / 鉴权头
│   ├── util/Files.kt                    # 打开、分享、大小与时间格式化
│   └── ui/
│       ├── AppRoot.kt                   # Scaffold + 导航 + 详情弹层 + 导出
│       ├── AppViewModel.kt              # 目录、筛选、下载、账号、更新
│       ├── LoginScreen.kt               # 官方登录页 WebView + 凭据读取
│       ├── ReaderScreen.kt              # 在线阅读（WebView）
│       ├── PdfReaderScreen.kt           # 内置离线 PDF 阅读器
│       ├── components/BookComponents.kt # 封面、卡片、筛选 Chip、空状态
│       ├── screens/                     # 教材库 / 详情 / 书架 / 设置
│       └── theme/                       # Material 3 色板与动态取色
└── res/                                 # 主题、颜色、自适应图标、FileProvider
```

## 数据来源与限制

- **目录**：内置快照来自平台公开目录（`s-file-*.ykt.cbern.com.cn/zxx/ndrs/resources/tch_material/`），只保留书名、学段、学科、年级、版本、册次、大小、封面地址。
- **下载**：点击下载时才请求详情接口换取 PDF 地址。登录后走带签名的私有 CDN；未登录时退到公开 CDN，只有部分教材可用。
- **离线**：目录、封面（Coil 磁盘缓存）和已下载 PDF 都保存在本机；没有网络时仍可筛选教材、打开已下载课本。
- 平台接口和资源权限可能随时调整，届时需要更新代码。
- 封面图、PDF 均直连平台 CDN，App 不经过第三方服务器，也不收集任何数据。

## 已知限制

- 下载跑在 App 进程内（没有前台服务），长时间切到后台可能被系统回收；重要教材请用「另存为」保存到系统下载目录。
- 文件保存在 App 专属目录（`Android/data/com.example.smarttextbook/files/Download`），卸载 App 会一并删除。
- 在线阅读依赖平台网页本身；平台改版后可能需要调整入口地址。
- 登录凭据保存在 App 私有 SharedPreferences 中（未额外加密）；共用设备上建议用完退出登录。

## 参与贡献

欢迎 Issue 和 PR。提交前请确保 `./gradlew :app:assembleDebug` 能通过，并尽量附上设备型号和系统版本。

## 开源协议

[MIT](LICENSE) © SmartTextbook contributors

教材内容、封面图和平台接口的版权归各自权利人所有，不在本协议授权范围内。

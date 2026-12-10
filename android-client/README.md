# IntRuoyi 安卓横屏客户端

安装并启动后自动打开 `http://172.30.30.57:8081/`，固定横屏，隐藏标题栏、状态栏和导航栏。系统允许用户从屏幕边缘临时呼出导航栏；此应用不是锁机模式。

支持网页 JavaScript、登录存储、系统文件选择和返回上一页。页面加载失败时显示真实错误并提供重新加载按钮。应用需要 Android 11 或更高版本、系统 Android WebView，以及能访问该服务器的内网连接；不提供离线网页。

网页 HTTP/HTTPS 文件下载由 WebView 的 DownloadListener 交给系统浏览器处理，浏览器负责下载提示和安装入口；缺少浏览器或链接不受支持时明确提示错误。此入口用于无需登录凭证的公开下载地址，不转发应用登录会话，也不直接安装 APK。

在指定站点左下角现有版本区域中，APK 额外附加 `APK yyyy-MM-dd-HH-mm-ss`，版本来自实际安装包的 `versionName`。普通浏览器继续只显示网站版本。此功能由 APK 加载的 `res/raw/apk_version_badge.js` 完成，不依赖网站发布，也没有 JavaScript 原生权限桥；仅针对 HOME 同源页面的 `[data-testid="release-info-dock"]`。页面、菜单异步加载或重新挂载时自动更新，保留网站原有版本和刷新操作。该版本区域的 DOM 标识是客户端与站点的显示约定，修改时须同步核验 APK。

## 构建 APK（Windows）

沿用已有安卓展厅工程的 Android SDK 直接构建方式，不依赖 Gradle、Android Studio 或第三方应用库。

前置条件：JDK 17 或更高版本（java、javac、jar、keytool 在 PATH 中）、Android SDK Platform 36、Build Tools 35.0.0。

本机 Android SDK 位于 `E:\AndroidBuildTools\sdk`，模拟器配置和设备数据位于 `E:\AndroidBuildTools\user-home`。用户环境变量指向 E 盘；已有 PowerShell 窗口可先执行 `. E:\AndroidBuildTools\android-env.ps1` 加载新路径。

本机通过 `E:\AndroidBuildTools\Android-Terminal.cmd` 构建，通过 `Start-Emulator.cmd` 启动模拟器；安卓会话的临时目录、Java 用户目录和工具缓存指向 E 盘。构建需要 `ANDROID_BUILD_HOME`，本机为 `E:\AndroidBuildTools`，也可显式传入 `-AndroidBuildHome`。签名不存在时直接报错，不自动生成新签名。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\android-client\build-apk.ps1 -SdkRoot E:\AndroidBuildTools\sdk
```

输出：仓库根目录 `output/android/IntRuoyi-北京时间版本号-debug.apk`。构建会验证 APK 签名并打印应用元数据和 SHA256。安装包使用本机持久保存的调试签名，供内网侧载安装；正式签名发布不在本次范围内。密钥位于 `$env:ANDROID_BUILD_HOME\signing\IntRuoyiAndroidBuild\android-debug.keystore`，本机实际在 E 盘，不进入仓库。

应用包名 `com.intruoyi.tablet`，与之前的瑛泰展厅应用独立，可以同时安装。HTTP 明文仅允许指定服务器 IP。服务器端口或入口变更需修改 `MainActivity.java` 中的 `HOME` 并重新打包；IP 变更时还需同步 `network_security_config.xml`。

## 本次验证

2026-12-07：APK 编译、签名校验、Android 15 平板模拟器安装及冷启动通过；实际加载目标站点登录页，截图确认横屏及状态栏、导航栏隐藏。模拟器刚开机时网络尚未就绪，应用如实显示 `ERR_ADDRESS_UNREACHABLE`；网络就绪后重新启动已正常加载。截图保存在 `output/android/intruoyi-launch.png`。

本次未执行账号登录、网站业务操作或实体平板验证。

2026-12-07 全屏修复（versionCode 2）：补齐 WebChromeClient 的原生全屏视图显示和退出处理，安卓返回键先退出网页全屏，保留应用横屏沉浸显示。旧 APK 在原生集成测试中确认 `document.fullscreenEnabled` 为 false；修复包通过相同测试，实际点击 HTML 元素进入全屏，验证三轮进入/退出、网页主动退出、安卓返回键退出及原生视图恢复。测试使用独立内存 HTML，只验证 WebView 全屏接口，不代表生产作业业务 E2E 已完成。

原生回归测试：在任务自有模拟器安装待测 APK 后执行（请勿针对正在使用的实体设备运行，此测试会替换当前页面）：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\android-client\tests\run-fullscreen-test.ps1 -SdkRoot E:\AndroidBuildTools\sdk -Serial emulator-5580
```

2026-12-07 APK 版本显示（versionCode 3）：构建和签名校验通过。原生集成测试验证安装包版本与标签一致、菜单延迟出现和重建后正常显示、重复执行不产生重复标签、原网页版本保留、没有 APK 客户端处理的普通 WebView 不显示 APK 标签；全屏进入/退出/返回键测试同时通过。未执行实体平板验证或生产业务操作。

2026-12-08 下载修复（versionCode 4，versionName 2026-12-08-18-02-32）：旧客户端没有 DownloadListener，应用内点击下载链接没有处理。最终实现交给系统浏览器；原生集成测试从内存 HTML 真实点击网站现有公开 APK 链接，确认 ACTION_VIEW 的地址和 BROWSABLE 类型正确，并确认浏览器取得前台焦点；全屏及版本显示回归同时通过。未验证实体 Pad 下载、浏览器确认下载后的文件或覆盖安装，不代表网站业务 E2E。调查时网站下载地址仍为 2026-12-07-12-53-48 旧包，本次未发布或替换服务器文件。曾尝试 DownloadManager，但模拟器任务持续 PENDING，最终代码没有采用该方案。

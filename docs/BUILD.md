# 从源码构建

在 Windows x64 上使用 PowerShell 7、Git、JDK 17 和 Android SDK（平台 36、Build Tools 35.0.0）。设置 `JAVA_HOME` 和 `ANDROID_HOME`，Node.js 用于本地模拟测试。Android 项目使用自带 Gradle Wrapper。

从仓库根目录执行以下命令。工具目录需有数 GB 空闲空间。setup.ps1 下载并校验 Go、NDK 及部分 Android 工具，不包含完整的 SDK 平台 36。core.ps1 在工具目录检出固定版本的 CLIProxyAPI，并通过 overlay 构建。请为本项目选择独立的工具目录。

```powershell
$tools = 'D:\SunnyBuild'
.\setup.ps1 -Tools $tools
foreach ($arch in 'arm64','amd64') {
    .\core.ps1 -Tools $tools -Arch $arch
    $abi = if ($arch -eq 'arm64') { 'arm64-v8a' } else { 'x86_64' }
    $dest = "Android\app\src\main\jniLibs\$abi"
    New-Item -ItemType Directory -Force $dest | Out-Null
    Copy-Item "$tools\libaurum-$arch.so" "$dest\libaurum.so"
}
$env:GG_RELEASE_REPOSITORY = 'qingtian-yong/SunnyGateway'
Push-Location Android
try {
    .\gradlew.bat :gateway:test :app:assembleDebug
} finally { Pop-Location }
```

调试包位于 `Android/app/build/outputs/apk/debug/`。正式构建使用 `:app:assembleRelease`，签名通过环境变量 `ANDROID_KEYSTORE_PATH`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD` 提供。自行签名的 APK 无法覆盖签名不同的发行包。不要提交密钥库或账号文件。

## 本地模拟测试

```powershell
.\core.ps1 -Tools $tools -Arch host
node tests/core.cjs "$tools\sunny-test.exe"
node tests/core.cjs "$tools\sunny-test.exe" --no-ais
```

测试使用本机模拟上游，覆盖模型列表、搜索工具选择、JSON 和 SSE 响应。真实账号的授权、额度与模型可用性需单独验证。

## 验证版本更新

- `:gateway:test` 检查正式版 APK 筛选、版本比较和自动检查间隔。
- 在装有 Python、Playwright 和 Chromium 的环境中，从仓库根目录运行 `python tests/updates.py`。该测试使用本地网页资源和模拟的 Android 接口，覆盖首次启动、发现新版、跳过、关闭自动检查和手动重试。
- 正式发布时，GitHub 标签与附件名需匹配。例如 v1.5 对应 `SunnyGateway-1.5.apk`。使用与旧版一致的签名，确认签名和版本号后再发布。草稿、预发布和没有完整 APK 附件的版本不会触发提醒。
- 测试版包名为 `cn.aurum.gateway.dev`，与正式版数据独立。调试前先停止另一版本的网关，以免占用同一监听端口。

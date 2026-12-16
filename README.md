# 晴天网关 v1.5 测试版

[预发布说明](https://github.com/qingtian-yong/SunnyGateway/releases/tag/v1.5-dev) · [对应源代码](https://github.com/qingtian-yong/SunnyGateway/tree/54ed54bba9225cc5fff21902cee378a5390dc938) · [AGPL-3.0](https://github.com/qingtian-yong/SunnyGateway/blob/54ed54bba9225cc5fff21902cee378a5390dc938/LICENSE)

下载 `SunnyGateway-1.5-dev.apk` 并使用 `SHA256SUMS.txt` 验证。独立包名 `cn.aurum.gateway.dev`，可与正式版共存。两版网关请勿同时启动。

按源代码中的构建说明准备原生库与工具。此包复用 v1.4 的 ARM64 和 x86_64 原生库。从 Android 目录执行 `./gradlew --init-script /path/to/preview-build.gradle :app:assembleDebug`，可生成同配置、关闭调试的测试包。应用测试签名取决于本地签名配置。

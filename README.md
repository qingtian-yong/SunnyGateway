[![晴天网关 · 为 RP 与酒馆连接 AI 模型](docs/sunny-gateway.png)](https://github.com/qingtian-yong/SunnyGateway/releases/download/v1.4/SunnyGateway-1.4.apk)

# 晴天网关 · Sunny Gateway

**[下载 Android 版 v1.4（APK，69.2 MiB）](https://github.com/qingtian-yong/SunnyGateway/releases/download/v1.4/SunnyGateway-1.4.apk)**　·　[版本说明与校验文件](https://github.com/qingtian-yong/SunnyGateway/releases/tag/v1.4)　·　[下载宣传图](https://github.com/qingtian-yong/SunnyGateway/releases/download/v1.4/sunny-gateway.png)

在安卓手机上运行的本地 AI 反向代理。把 Codex、Gemini 和 Kimi 接到同一个 OpenAI 兼容地址。在同机运行的 SillyTavern（酒馆）或其他 RP 客户端里，换模型时只需换模型 ID。

支持 **Android 10 及以上**，安装包内含 ARM64 和 x86_64 两种架构。需自备有权限的账号或 API Key。角色卡和对话由你的 RP 客户端管理。

## 检查更新

- **v1.4** 在「设置 → 检查更新」手动查询正式版，无需启动网关。更早版本可从本项目的[发布页](https://github.com/qingtian-yong/SunnyGateway/releases)下载安装包。
- **v1.5 起** 首次打开会显示本版更新内容。本版修复了部分 Google 账号刷新模型目录后找不到 Gemini 4 Neon（`4n`）的问题。
- 自动检查默认开启。打开首页时，每 24 小时最多自动查询一次 GitHub 正式版。发现新版后可下载 APK、查看发布页、稍后再说或跳过该版本。在「设置 → 版本更新」可以关闭自动检查。手动检查不受间隔和跳过记录限制。

检查更新只向 GitHub 请求公开发布信息，请求头包含当前应用版本。不会上传模型密钥、账号或聊天内容。下载会打开系统浏览器，安装需由你确认。

## 把酒馆接到晴天

1. 在手机上打开晴天网关，点「启动网关」。在「模型服务」里选一个服务，按提示完成授权或填写上游 API Key。
2. 打开「模型」并刷新列表。点按目标模型，复制完整 ID。也可以先在「调试」里发一句短消息，确认账号和模型可用。
3. 在酒馆的 API 连接设置选择 Chat Completion，再选自定义 OpenAI 兼容来源。按下表填写并连接。

| 客户端字段 | 填写内容 |
| --- | --- |
| Base URL | `http://127.0.0.1:8317/v1` |
| API Key | 点晴天首页的「API Key」复制本机密钥，前缀为 `au-` |
| Model | 粘贴刚复制的模型 ID，保留完整后缀 |
| 流式输出 | 可开启，支持 SSE |

仅当客户端要求**完整聊天地址**时填写 `http://127.0.0.1:8317/v1/chat/completions`。另有 `/v1/models` 和 `/v1/responses` 接口。

> 酒馆的服务端也要运行在这台手机上。如果只是用手机浏览器打开电脑或云端的酒馆，`127.0.0.1` 会指向那台服务器，无法连接手机网关。

## 选择服务与搜索模式

| 服务 | 接入方式 |
| --- | --- |
| GPT | ChatGPT 账号授权 Codex，或 OpenAI API Key |
| Gemini | Google 账号（PG），或 Google AI Studio API Key（AIS） |
| Kimi | Kimi Code 设备授权，或 Moonshot 中国站 API Key |

**模型列表规则**

- 保存 Google AI Studio 密钥后才显示 `ais-` 模型。移除密钥后，列表与调试台同步隐藏这些模型。Google 账号接入的 PG 模型独立保留。
- 仅 Gemini 4 和 GPT-6.3 系列按上游支持的档位显示推理强度。其他模型保留默认调用方式和原有的搜索选项。

写角色剧情时，可在「模型」里选「不搜索」（`-plain`）。需要查资料时，选「可联网」（`-web`）允许模型调用搜索工具。是否实际检索由上游决定。只使用列表提供的选项，部分模型没有搜索或推理档位。关闭搜索后，推理仍需联网。

在「调试」里可以设置系统提示词、温度、Top P、Top K 和输出上限，试聊后可复制请求。调试台的参数只作用于试聊，酒馆的生成参数在酒馆内设置。

## 连接排查与隐私

- **无法启动**　检查 8317 端口是否被其他网关占用。切到后台后断开，可在设置中查看前台通知、电池优化和可选的悬浮窗。系统仍可能回收进程。
- **鉴权失败**　重置本机密钥后需要重新复制到客户端。若调试台也报错，检查上游账号权限、模型 ID 和剩余额度。
- **数据流向**　网关监听 `127.0.0.1`，请求中的对话、角色设定和其他上下文会转发给所选服务商。试聊和正式请求都可能消耗额度。
- **凭据**　上游凭据保存在应用私有目录。只把本机密钥交给可信客户端。分享截图、日志或复制出的请求前请移除敏感信息。

## 开发与致谢

[构建与测试](docs/BUILD.md) · [AGPL-3.0](LICENSE) · [第三方声明](Android/app/src/main/assets/NOTICES.txt)

晴天网关基于 [GG Gateway](https://github.com/GoldenglowMeow/GGGateway) 的 Android 和共享代码开发，沿用其 Google 账号接入与模型能力，修改了界面、模型路由、端口与服务生命周期，新增本机调试台和多服务接入。感谢原项目作者。

网关核心使用 [CLIProxyAPI v8](https://github.com/router-for-me/CLIProxyAPI/tree/466d4c96b57575601b078317a09e5ee12a142f54)，通过 Go overlay 添加搜索模式和 Android 进程管理，保留 [MIT 许可](Android/app/src/main/assets/CLIProxyAPI-LICENSE.txt)。本项目与上述服务商无官方关联。

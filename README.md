# GG Chat

[![Release](https://img.shields.io/github/v/release/ikunboy982688/ggchat?label=release&color=4d6bfe)](https://github.com/ikunboy982688/ggchat/releases/latest)
[![License](https://img.shields.io/badge/license-AGPL--3.0-blue)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-7.0%2B-3ddc84)](https://github.com/ikunboy982688/ggchat/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff)](https://github.com/ikunboy982688/ggchat)
[![Build](https://img.shields.io/badge/build-Gradle%208.9-02303a)](https://github.com/ikunboy982688/ggchat)

**全网还原度最高的开源 DeepSeek 安卓客户端**（非官方）。

Kotlin + Jetpack Compose 实现；对话走 DeepSeek 公开的 API，**需要你自己的 API Key**。
所有数据（会话、附件、设置）只保存在本机，不上传任何服务器。

> **本项目与 DeepSeek 官方没有任何隶属关系**，不是官方产品。
> 如果你想要最稳定、功能最全的体验，请使用官方 App。

## 下载

- 最新安装包：<https://github.com/ikunboy982688/ggchat/releases/latest>
- 需要 Android 7.0+（minSdk 24），约 4 MB
## 亮点

- **界面高度还原**：布局、间距、圆角、动效曲线与官方 App 几乎一致，切换页面/展开思考/胶囊选中时的过渡都做了同样的处理，日常使用几乎分辨不出差别。
- **走官方 API**：默认接 `api.deepseek.com`，用你自己的 Key 直连，模型能力、联网搜索、文件解析、语音合成全部来自官方服务 —— 所以**体验和原版基本相同**，不是本地模拟。
- **两种模式对应官方的两档模型**：

| 模式 | 模型 | 说明 |
|---|---|---|
| 快速模式 | `deepseek-flash` | 响应快，适合日常问答 |
| 专家模式 | `deepseek-v4-pro` | 更强推理与 Agent 能力 |

> 官方在 [DeepSeek-V4-Pro 正式版上线公告](https://api-docs.deepseek.com/zh-cn/news/news260813/) 里也是这么做的：
> 「用户可以通过 APP 或网页端选择**“专家模式”**使用全新的 V4 Pro 正式版模型，API 模型名不变。」

- **深度思考**：思考过程单独折叠展示，支持随时展开、停止、继续生成。
- **智能搜索**：输入框下方一键开关，搜索与读链接由服务端工具完成，回答带来源引用。
- **通话与语音**：语音通话页有同样的流体光球（静音/聆听状态切换）、可直接打断；朗读音色选择用同款流体色块预览，四种音色与官方一致。
- **更多**：图片/文档附件、语音输入与朗读、MCP 工具、公式与 Mermaid 渲染、聊天背景。

## 功能

- **对话**：流式输出、深度思考、停止 / 继续、重新生成、编辑提问
- **模式**：快速（flash）/ 专家（v4-pro），支持温度与上下文预算
- **联网与工具**：智能搜索、读链接（服务端工具，部分模型不支持）
- **附件**：图片（视觉理解）、PDF / Word / PPT / txt / md / csv 等文档
- **语音**：录音转文字、朗读（TTS，可调语速与音色）
- **通话**：语音对话页面（VAD 端点检测）
- **本地能力**：会话搜索、导出 / 导入（`.ggbak`）、MCP 工具、公式与 Mermaid 渲染
- **个性化**：深浅色、字号、聊天背景（导入图片、模糊 / 遮罩）
- **隐私**：无账号体系、无统计上报、无广告
## 截图

| 首页 | 对话（文档提问 + 深度思考） |
|---|---|
| <img src="docs/screenshots/home.png" width="300"> | <img src="docs/screenshots/chat.png" width="300"> |

| 设置 | 个性化（聊天背景） |
|---|---|
| <img src="docs/screenshots/settings.png" width="300"> | <img src="docs/screenshots/personalize.png" width="300"> |

| 语音通话（静音态） | 语音通话（聆听中） | 朗读音色 |
|---|---|---|
| <img src="docs/screenshots/call.png" width="240"> | <img src="docs/screenshots/call-listening.png" width="240"> | <img src="docs/screenshots/voice.png" width="240"> |
## 构建

要求：

- JDK 17
- Android SDK Platform 36（`compileSdk = 36`，`minSdk = 24`）
- Gradle 8.9（仓库自带 wrapper）

```bash
./gradlew assembleDebug      # 调试包
./gradlew assembleRelease    # 正式包（R8 裁剪 + 资源压缩）
./gradlew testDebugUnitTest  # 单元测试
```

`local.properties`（可选，不提交）：

```properties
sdk.dir=D:\\Android\\Sdk

# 只有 debug 构建会把这两个值编译进去，方便本地自测；release 永远是空 Key
DEEPSEEK_API_KEY=sk-xxxxxxxx
DEEPSEEK_BASE_URL=https://api.deepseek.com/v1
```

> 仓库**不包含**签名密钥。需要正式签名时，在仓库外放一份 `keystore.properties`；
> 该文件不存在时，release 产出未签名包（可自行签名）。

## 使用

1. 首次启动会显示 20 秒说明页（非官方产品、需自备 Key、对话由自己的 Key 直连）；
2. 到 [platform.deepseek.com](https://platform.deepseek.com) 创建 API Key；
3. App 内「设置 → 账号管理」填入 Key，点「测试」确认可用；
4. 回到对话页开始使用。

会话、附件与设置都只存在本机；导出的 `.ggbak` 备份包含会话与偏好设置。

## 版本与更新

- 版本号规则、发版步骤见 [docs/VERSIONING.md](docs/VERSIONING.md)；
- 应用内更新：进 App 时静默查一次（24 小时最多一次，可「跳过此版本」），也可以「设置 → 关于 → 检查更新」手动触发；
  拉取仓库根目录的 `latest.json`（首选 `raw.githubusercontent.com`，不通时自动回退到 `gh-proxy.com` 镜像）后比对 `versionCode`；
- 完整流程见 [docs/UPDATE-FLOW.md](docs/UPDATE-FLOW.md)。

## 目录结构

```
app/src/main/java/com/ggchat/android/
├── core/            协议层（Anthropic 兼容后端、SSE 解析、模型与工具定义）
├── data/            本地存储（会话、设置、备份、聊天背景、更新检查）
├── audio/           录音、频谱、音频后处理
└── ui/              Compose 界面（chat / call / settings / theme / components）
```

## 许可

[AGPL-3.0](LICENSE)。

## 声明

- 本项目为非官方客户端，与 DeepSeek 官方无隶属关系，也不代表其立场；
- 仓库为独立实现，不含官方闭源 App 的代码与商标素材（图标为自绘或开源图标）；所用开源组件见 [NOTICE.md](NOTICE.md)；
- 使用本项目产生的任何内容与后果由使用者自行承担，请遵守 DeepSeek 的服务条款。

## English

Unofficial, open-source **Android client for the DeepSeek API** — Kotlin + Jetpack Compose.

- **Bring your own API key** (no account, no ads, no in-app purchases); chats, attachments and settings stay on the device.
- **UI and motion parity** with the official app: quick/expert mode switch, deep-thinking and smart-search toggles, auto read-aloud, side drawer, hold-to-talk with slide-up-to-cancel.
- **Real-time progress in the notification shade** while a reply streams (characters + elapsed time).
- **In-app update check** on launch with mirror fallback; ~4 MB R8-minified APK, Android 7.0+.

Download: <https://github.com/ikunboy982688/ggchat/releases/latest> · Not affiliated with DeepSeek.
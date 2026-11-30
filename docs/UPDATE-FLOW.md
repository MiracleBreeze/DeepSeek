# 发版与更新流程

## 一、发版前

1. 改 `app/build.gradle.kts`：

```kotlin
versionCode = 10001      // 严格递增（规则见 VERSIONING.md）
versionName = "1.0.1"
```

2. 跑测试与构建：

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

3. 校验签名与 SHA256：

```bash
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
certutil -hashfile app/build/outputs/apk/release/app-release.apk SHA256   # Windows
shasum -a 256 app/build/outputs/apk/release/app-release.apk               # macOS/Linux
```

## 二、发布

1. 在 GitHub 建 Release（tag `v1.0.1`），上传 `app-release.apk`；
2. 更新仓库根目录的 `latest.json`（格式见 `docs/latest.example.json`）：

```json
{
  "versionCode": 10001,
  "versionName": "1.0.1",
  "apkUrl": "https://github.com/<owner>/<repo>/releases/download/v1.0.1/app-release.apk",
  "sha256": "<上一步的 SHA256>",
  "size": 4031842,
  "notes": "修复 …\n新增 …",
  "force": false
}
```

3. 确认 App 内 `SupportLinks.UPDATE_URL` 指向该文件的 raw 地址：

```
https://raw.githubusercontent.com/<owner>/<repo>/main/latest.json
```

## 三、App 内行为

「设置 → 关于 → 检查更新」（**手动触发**，不做启动静默检查）：

```
请求 latest.json
  ├─ 未配置 UPDATE_URL  → "更新通道还没配置"
  ├─ 请求失败           → "检查失败：HTTP xxx"
  ├─ versionCode ≤ 当前 → "已是最新版本 x.y.z"
  └─ 有新版本           → 弹窗（版本号 + 更新说明 + 包大小）
        ├─ 下载并安装 → 下载到 cache/update/ → 校验 SHA256（有才校验）
        │                → FileProvider 拉起系统安装器 → 用户点"安装"
        └─ 稍后
```

- Android 不允许静默安装，**必须用户点"安装"**；
- 需要 `REQUEST_INSTALL_PACKAGES`（已在 manifest 声明）；
- 新版签名必须与已装版本一致，否则系统拒绝覆盖。

## 四、每次发版的冒烟清单

1. 旧版 → 点检查更新 → 能发现新版；
2. 下载 → 安装 → 版本号变化、数据仍在；
3. 断网点检查更新 → 提示"检查失败"，不崩溃。
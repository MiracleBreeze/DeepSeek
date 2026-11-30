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

## 二之一、更新源与镜像（重要）

`raw.githubusercontent.com` 在国内经常连不上，所以 App 里配了镜像：首选 raw，失败后回退 `gh-proxy.com`
（`https://gh-proxy.com/https://raw.githubusercontent.com/<owner>/<repo>/main/latest.json`）。

选镜像只有一条硬标准：**改完 `latest.json` 几分钟内必须能取到新内容**。实测踩过的坑：

| 镜像 | 结论 |
|---|---|
| `gh-proxy.com` | ✅ 跟着仓库走，真机可用 |
| `cdn.jsdelivr.net` / `fastly` / `gcore` | ❌ `@main` 的分支解析结果会被缓存很久，`purge` 之后仍返回旧文件 → 旧 JSON 指向已删除的 tag，下载 404 |
| `raw.githack.com` | ❌ 部分真机 TLS 连不上 |

发布后用这两条核对两边内容一致（`versionCode` 和 `sha256` 都要对）：

```bash
curl -s https://raw.githubusercontent.com/<owner>/<repo>/main/latest.json
curl -s "https://gh-proxy.com/https://raw.githubusercontent.com/<owner>/<repo>/main/latest.json"
```

## 三、App 内行为

进 App 时会**静默检查**一次（24 小时最多一次，失败不提示），也可以在「设置 → 关于 → 检查更新」手动触发：

```
（启动时 / 手动）请求 latest.json（首选 raw，失败回退镜像）
  ├─ 全部失败           → 静默（启动时）/ "检查失败：…"（手动）
  ├─ versionCode ≤ 当前 → 手动："已是最新版本 x.y.z"；启动：什么也不显示
  └─ 有新版本           → 启动：会话页顶部横幅「发现新版本 x.y.z · 查看 / 跳过」
         ├─ 查看 → 更新弹窗（版本号 + 更新说明 + 包大小）→ 下载并安装
         │        → 下载到 cache/update/ → 校验 SHA256（有才校验）
         │        → FileProvider 拉起系统安装器 → 用户点"安装"
         └─ 跳过 → 记住该 versionCode，同一版本不再提示（下个版本照常）
```

- Android 不允许静默安装，**必须用户点"安装"**；
- 需要 `REQUEST_INSTALL_PACKAGES`（已在 manifest 声明）；
- 新版签名必须与已装版本一致，否则系统拒绝覆盖。

## 四、每次发版的冒烟清单

1. 旧版 → 启动进 App → 横幅能发现新版（或手动检查）；
2. 下载 → 安装 → 版本号变化、数据仍在；
3. 断网点检查更新 → 静默不打扰（启动）/ 提示"检查失败"（手动），不崩溃；
4. 点「跳过」后重启 → 同一版本不再提示；
5. 发完后 `curl` raw 与 gh-proxy 两个地址，确认 `versionCode` 和 `sha256` 都是新版本；
6. 把 `latest.json` 里的 `sha256` 和 Release 资产的 `sha256` 对一遍（GitHub Release 页面会显示 digest）。

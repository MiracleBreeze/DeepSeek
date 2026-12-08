# 版本号规则（VERSIONING）

## 规则

```
versionCode = major * 10000 + minor * 100 + patch
versionName = "<major>.<minor>.<patch>"
```

| versionName | versionCode |
|---|---|
| 1.0.0 | 10000 |
| 1.0.1 | 10001 |
| 1.1.0 | 10100 |
| 2.0.0 | 20000 |

- **覆盖安装只看 versionCode**：每次发版必须让它严格递增，否则用户装不上（会提示"应用未安装"）。
- 修复类发版升 patch；功能类升 minor；不兼容改动（例如换签名、数据结构迁移）升 major。

## 首个公开版

**1.0.0 / versionCode 10000**。

之前的 0.1.0（versionCode 1）只用于本机自测，不对外发布。

> 1.0.1–1.0.4（versionCode 10001–10004）只在小范围内部装过，已作废并从 Releases 删除。
> 装过那批测试版的设备因为 versionCode 回落，覆盖安装会被系统拒绝，需要卸载重装一次。

## 签名

- release 使用**仓库外**的签名密钥（`keystore.properties` 指向的 jks，alias `deepseek`，RSA4096/30 年）；
- **必须一直用同一个 keystore**：换签名会导致所有用户无法覆盖安装，只能卸载重装；
- 请自行妥善备份：换签名会导致所有用户无法覆盖安装。
  以及 `deepseek-keystore-M627.zip`。
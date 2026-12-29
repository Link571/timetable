# 构建与发布指南

所有命令均在仓库根目录运行。

## 持续集成与发布前检查

[Android CI](https://github.com/Link571/timetable/actions/workflows/android.yml) 在推送到 `master` 或提交 PR 时并行运行构建与模拟器测试。也可在 Actions 中手动运行。

- 构建 Debug 和两个未签名 Release APK，运行两种构建的单元测试及 Debug Lint。通用 APK 与 [v2.3.3 正式包](https://github.com/Link571/timetable/releases/tag/v2.3.3) 的 50,566,608 字节比较，增长超过 5% 时告警。签名和对齐会造成少量差异。
- 模拟器执行 `:app:connectedDebugAndroidTest`。Room 迁移测试从仓库的 v2 结构建库，升级到 v3 后检查课程、周次、作息和特殊日期。变更数据库时请一并提交 `app/schemas` 下的新结构及迁移测试。
- 在 Actions 的任务摘要中查看通过、失败和跳过数量。缺少报告、没有用例通过、必要迁移测试缺失或跳过都会使任务失败。失败报告保留 7 天。

## 构建双 APK

使用 [Android ABI 分包](https://developer.android.com/build/configure-apk-splits)。仅在指定 `-PsplitApks=true` 时启用，日常运行保持原样。设置好 `ANDROID_HOME` 并安装 Build Tools 35.0.0 后，可在项目根目录执行以下命令。

```powershell
.\gradlew.bat -PsplitApks=true :app:assembleRelease
python .github/ci/apk_pair.py app/build/outputs/apk/release
```

下表是基于 v2.4.0 代码的本地未签名构建实测。签名后的大小略有变化。已发布的 v2.4.0 仍提供单个通用包。

| 后续发布文件 | 适用设备 | 实测大小 |
| --- | --- | ---: |
| `timetable-arm64-v8a.apk` | 支持 64 位 ARM 应用的手机和平板 | 20.59 MB |
| `timetable-universal.apk` | arm64-v8a、armeabi-v7a、x86、x86_64，架构不确定时选此包 | 50.58 MB |

两个包都保留离线中文 OCR。CI 会比对包名、版本、原生库架构、ARM64 库和识别模型，并在任务摘要中展示体积。

## 配置自动发布

1. 在 [仓库 Environments](https://github.com/Link571/timetable/settings/environments) 创建 `android-release`，仅允许匹配 `v*` 的标签部署。建议通过仓库规则限制版本标签的创建、修改和删除权限。
2. 在该环境中配置下表的 [Environment secrets](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets)。请沿用正式版密钥，避免用户无法覆盖升级。

| 名称 | 内容 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | 正式签名密钥库文件的单行 Base64 |
| `ANDROID_STORE_PASSWORD` | 密钥库密码 |
| `ANDROID_KEY_ALIAS` | 正式签名密钥别名 |
| `ANDROID_KEY_PASSWORD` | 对应的密钥密码 |

如果已安装并登录 GitHub CLI，可在 PowerShell 中将密钥库直接写入环境。将示例路径替换为本机路径。不要把密钥、Base64 或密码提交到仓库或输出到日志。

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path '.\release.jks').Path)) |
  gh secret set ANDROID_KEYSTORE_BASE64 --env android-release --repo Link571/timetable
```

## 发布新版本

1. 递增 `app/build.gradle.kts` 中的 `versionCode`，将 `versionName` 更新为带 v 的版本号，例如 `v2.4.1`。在 [CHANGELOG.md](../CHANGELOG.md) 添加唯一的同名二级标题（例如 `## v2.4.1`）和更新内容。
2. 将改动合入 `master`，确认 CI 通过。在对应提交上执行 `git tag v2.4.1` 和 `git push origin v2.4.1`。请替换为实际版本号，推送新标签会触发正式发布。
3. 构建和模拟器测试通过后，发布任务检查提交是否属于 master、标签和版本是否一致，再使用 [apksigner](https://developer.android.com/tools/apksigner) 签名并核验已有正式证书指纹。仅发布任务申请 `contents: write`。工作流从更新日志生成说明，上传两个 APK 和 `SHA256SUMS.txt` 至草稿，核对远端摘要后公开为最新正式版。

如果配置错误，在 Actions 查看失败步骤。修复 Secrets 后可在构建产物保留期（3 天）内重跑失败任务。若已有同名草稿，请先检查附件和摘要，避免重复创建。可在 Android CI → Run workflow 填写 `candidate_tag` 复核已公开版本的签名。普通分支推送、PR 和手动检查均不会发布。

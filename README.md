# 课程表 · Timetable

[![Android CI](https://github.com/Link571/timetable/actions/workflows/android.yml/badge.svg?branch=master)](https://github.com/Link571/timetable/actions/workflows/android.yml)

一款面向学生的 Android 课程表应用。打开首页就能看到正在上的课，或者下一节课的时间和教室。课程数据保存在本机，无需注册账号。

**v2.4.0** · Android 7.0 及以上 · Java · Room · Material 3

[查看已发布版本](https://github.com/Link571/timetable/releases) · [更新日志](CHANGELOG.md) · [隐私说明](PRIVACY.md) · [反馈问题](https://github.com/Link571/timetable/issues)

| 校园晨光启动页 | 本周课表 | 深色模式 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/launch.png" width="240" alt="小芽日历与校园晨景"> | <img src="docs/screenshots/week.png" width="240" alt="浅色周课表，突出显示正在上的物理实验"> | <img src="docs/screenshots/night.png" width="240" alt="深色周课表"> |

截图来自 Android 16 模拟器，使用示例数据。

> **从 v2.3.0 或更早版本升级？** 由于应用包名已变更，请先在旧版中导出课表，确认新版导入成功后再卸载旧版。详见[旧版数据迁移](CHANGELOG.md#旧版数据迁移)。

## 开始使用

1. 首次打开时，点「创建第一个学期」，填写学期名称、教学周数和第一周的日期。应用会将日期对齐到该周周一。
2. 新建学期时点「设置每节课时间」，也可稍后进入「设置 → 课程时间设置」修改。
3. 在「课表」里点空白时段，星期和开始节次会自动填好。输入课程名称和教室，选择结束节次及全周、单周、双周或自定义周次。
4. 左右滑动或点箭头切周，点周次标题直接跳转，点「今天」回到当前教学周。浏览其他周不会改变桌面小组件显示的今日课程。

## 智能首页与课表显示

首页按节次统计当天课程，连上两节计为两节。上课前显示首节时间，上课中显示下课倒计时，课间提示下一节还有多久，午休时提示下午开课时间。18:00 后，如果当天已无待上课程且明天有课，首页会预告明天的节数和首节时间。

在「设置 → 课表显示模式」选择列数。显示模式只影响周课表，不影响上课提醒和桌面小组件。

| 模式 | 周课表显示 |
| --- | --- |
| 智能模式（默认） | 所选周的周六或周日有课时展开七列，其他周显示五列。计入补课，排除停课、越界及非本周课程。 |
| 工作日模式 | 固定显示周一至周五，周末有课时提示次数。 |
| 完整模式 | 固定显示周一至周日。 |

升级后会保留已保存的显示模式。旧版学期作息和特殊日期会自动迁移到对应学期，无需重新录入。

## 排课与外观

- 在「设置 → 特殊日期安排」中选择单日或连续停课，也可让某天按另一日期的原课表上课。补课会替换目标日的课程，来源日不变。点已有安排可删除，课表、提醒和小组件会恢复原计划。
- 在课程表单的「周次安排」下方点「＋ 添加上课时间」，为同一课程设置其他星期、节次、教室与周次。保存前可点时段修改或移除。保存后各时段独立编辑。
- 在「设置 → 课表背景与外观」选择本地图片，调整背景强度、卡片不透明度、圆角和间距，或隐藏教室。点「恢复默认」可移除图片并重置外观。
- 特殊日期随学期导出。背景图片和外观设置仅保留在本机。

「课程」页将同一学期内课程名和教师相同的安排显示在一张卡片中，按星期、节次排序。搜索教室或星期仍会显示该课全部时段。点击某个时段可单独编辑或删除，修改课程名或教师后会重新分组。

## 常用操作

| 设置首页 | 学期管理 |
| :---: | :---: |
| <img src="docs/screenshots/settings.png" width="240" alt="按课表、偏好设置和其他分组的设置首页"> | <img src="docs/screenshots/semesters.png" width="240" alt="学期卡片列表，当前学期带有蓝色描边和当前标签"> |

| 想做什么 | 操作 |
| --- | --- |
| 新建或切换学期 | 进入「设置 → 学期管理」，点右上角「＋」新建学期，点卡片切换。蓝色描边和「当前」标签标明正在使用的学期。 |
| 编辑或删除学期 | 点卡片右侧的铅笔编辑，或点垃圾桶并确认删除。删除会一并移除该学期的课程，无法撤销，建议先导出备份。 |
| 检查更新 | 进入「设置 → 关于 → 检查更新」，联网查询 GitHub 最新正式版。发现新版本后可前往发布页下载。 |
| 修改固定课表 | 长按课程卡片，或在「课程」中搜索课程名、教师、教室或星期后编辑。 |
| 只调整一次课 | 切到目标周，点课程 →「调课 / 停课」，选择仅本周调课或停课，其他周保留原安排。 |
| 处理同一时段的多门课 | 点标有课程数量的格子，查看该周该时段的全部课程。 |
| 恢复误删的课程 | 在课程列表侧滑删除后，点底部提示中的「撤销」。 |
| 开启课前通知 | 在「设置 → 上课提醒」查看系统通知、通知渠道、精确闹钟和下次预计提醒时间，也可发送测试通知。提醒按设备当地时间安排。撤销精确闹钟权限后，请重新打开应用以安排普通闹钟，提醒可能延迟。 |
| 在桌面看课 | 在系统桌面的小组件列表中添加「课程表小部件」。 |

## 截图智能识别

首次使用时点「截图智能识别」，也可以从「课程」页右上角的扫描图标，或「设置 → 复制与导入导出」进入。中文识别模型随应用安装，截图可在本机离线识别。有关识别组件的诊断数据，见[隐私说明](PRIVACY.md#网络访问)。支持星期一或星期日首列的电子课表。可识别教务系统的大小节、单双周、同格多课、换行课程名，以及「教室（教师）」和「教师 教室」等写法。低分辨率截图的小字可能缺失或误识别，请逐项核对。

1. 选择一张清晰截图，保留星期和左侧节次。可旋转、自动裁剪或手动调整边框。
2. 识别后确认蓝框覆盖课程区域，排除表头和节次栏。双指缩放，拖动蓝线修正格子。点网格下方的课表结构按钮可切换周日首列、调整行列数，或指定每行两节。遇到不等高的大节，请保留识别出的原始行数。
3. 在列表或课表预览中点击课程，对照原图修改课程名、教师、教室和节次。漏识别可以补录，取消勾选的项目不会导入。
4. 截图没有周次时，用「批量周次」明确指定，例如「16」「1-16单周」「1-8,10-16」或「每周」。单周截图无法推断整学期安排。请留意截断的课程、换行的课程名和相似汉字。
5. 选择新学期并核实开学日期和周数，或选择已有学期追加。完全重复的安排会跳过，时间冲突需要额外确认。成功后会切换到目标学期。草稿只保存在内存中。

## 复制与备份

进入「设置 → 复制与导入导出」，可复制当前学期、导出 JSON 或从 JSON 新建学期。复制和导入都会切换到新学期，原学期仍可从学期列表中选回。

导入预览会列出节次、周次越界和时间冲突的课程。你可以为新学期调整作息、扩大学期周数，或点选课程修正周次。也可以明确保留原安排，越界部分暂不生效。取消预览不会新建或切换学期。

新版 JSON 使用 `format: 2`，以 `"monday": "2026-09-07"` 保存第一周周一的日历日期。旧版 `format: 1` 未记录时区，导入时请核对推算的周一，必要时点日期更正。v2.3.2 及更早的导入器不支持新版文件。

单学期 JSON 还会保存各节课的起止时间和特殊日期。旧文件缺少作息时，导入预览会提示沿用本机作息。缺少特殊日期时，请在导入后自行补充。单学期最多 2,000 条课程安排、2 MiB。越界记录可只改备注、教室或教师。需要替换原节次或周次时，在编辑页勾选对应的修正选项。工作日模式下导入周末课程时，可勾选切换到智能模式。

「全部学期备份与恢复」使用独立的 `backupVersion`，保存所有学期和当前学期标记，上限 8 MiB。可选择同时导出和恢复提醒提前量、课表显示模式和非本周课程显示偏好。请在同一入口选择「从备份恢复全部学期」。恢复会新增学期，不会覆盖已有记录。系统权限和提醒开关不会随文件恢复，请在「上课提醒」中复核。文件为明文，分享前请检查课程备注和特殊日期名称。

可以下载[示例课表](docs/example-semester.json)试用导入功能。示例从 2026 年 9 月 7 日开始，共 18 周，包含 11 条课程安排。导入后可编辑学期起始日期，或直接跳转到第 16 周查看截图中的双周课程。

## 从源码运行

使用 Android Studio 打开仓库根目录，安装 Android SDK Platform 35，使用 JDK 17 或兼容的 Android Studio 内置 JBR。等待 Gradle 同步完成后，选择 `app` 和 API 24 以上的模拟器或真机，点击 **Run**。

项目使用 Gradle Wrapper 8.10.2、Android Gradle Plugin 8.8.0，Java 源码兼容级别为 11。首次构建需要联网下载依赖。

在项目根目录执行以下 PowerShell 命令。macOS 或 Linux 下将 `.\gradlew.bat` 换成 `sh ./gradlew`。

```powershell
# 构建调试版，包名为 io.github.link571.timetable
.\gradlew.bat :app:assembleDebug

# 构建可与原应用共存的「课程表预览」，包名后缀为 .preview
.\gradlew.bat -PpreviewApp :app:assembleDebug

# 运行本地单元测试和 Android Lint
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug

# 连接模拟器或真机后运行仪器测试
.\gradlew.bat -PpreviewApp :app:connectedDebugAndroidTest
```

两种调试构建都输出到 `app/build/outputs/apk/debug/app-debug.apk`。如需保留两个 APK，请在下一次构建前将文件另存。

## 持续集成与发布前检查

[Android CI](https://github.com/Link571/timetable/actions/workflows/android.yml) 在推送到 `master` 或提交 PR 时并行运行构建与模拟器测试。也可在 Actions 中手动运行。

- 构建 Debug 和两个未签名 Release APK，运行两种构建的单元测试及 Debug Lint。通用 APK 与 [v2.3.3 正式包](https://github.com/Link571/timetable/releases/tag/v2.3.3) 的 50,566,608 字节比较，增长超过 5% 时告警。签名和对齐会造成少量差异。
- 模拟器执行 `:app:connectedDebugAndroidTest`。Room 迁移测试从仓库的 v2 结构建库，升级到 v3 后检查课程、周次、作息和特殊日期。变更数据库时请一并提交 `app/schemas` 下的新结构及迁移测试。
- 在 Actions 的任务摘要中查看通过、失败和跳过数量。缺少报告、没有用例通过、必要迁移测试缺失或跳过都会使任务失败。失败报告保留 7 天。

### 构建双 APK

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

### 配置自动发布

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

### 发布新版本

1. 递增 `app/build.gradle.kts` 中的 `versionCode`，将 `versionName` 更新为带 v 的版本号，例如 `v2.4.1`。在 [CHANGELOG.md](CHANGELOG.md) 添加唯一的同名二级标题（例如 `## v2.4.1`）和更新内容。
2. 将改动合入 `master`，确认 CI 通过。在对应提交上执行 `git tag v2.4.1` 和 `git push origin v2.4.1`。请替换为实际版本号，推送新标签会触发正式发布。
3. 构建和模拟器测试通过后，发布任务检查提交是否属于 master、标签和版本是否一致，再使用 [apksigner](https://developer.android.com/tools/apksigner) 签名并核验已有正式证书指纹。仅发布任务申请 `contents: write`。工作流从更新日志生成说明，上传两个 APK 和 `SHA256SUMS.txt` 至草稿，核对远端摘要后公开为最新正式版。

如果配置错误，在 Actions 查看失败步骤。修复 Secrets 后可在构建产物保留期（3 天）内重跑失败任务。若已有同名草稿，请先检查附件和摘要，避免重复创建。可在 Android CI → Run workflow 填写 `candidate_tag` 复核已公开版本的签名。普通分支推送、PR 和手动检查均不会发布。

## 代码导航

项目使用 XML 布局、View Binding 和 FragmentManager，页面通过 ViewModel 与 LiveData 观察 Room 中的课程数据。

- [周课表](app/src/main/java/io/github/link571/timetable/ui/timetable) · 周次切换、连课布局、冲突课程及下一节提示
- [课程管理](app/src/main/java/io/github/link571/timetable/ui/course) · 课程编辑、时段详情和搜索
- [设置与学期管理](app/src/main/java/io/github/link571/timetable/ui/settings) · 学期切换、作息设置、主题偏好和版本检测
- [数据仓库](app/src/main/java/io/github/link571/timetable/repository) · 学期与课程读写、单次调课、JSON 导入导出
- [提醒与日期工具](app/src/main/java/io/github/link571/timetable/util) · 教学周计算、作息校验和闹钟安排
- [桌面小组件](app/src/main/java/io/github/link571/timetable/ui/widget) · 今日课程列表和更新逻辑
- [本地单元测试](app/src/test) · [Android 仪器测试](app/src/androidTest)

## 开源协议

本项目采用 [MIT 许可证](LICENSE)。

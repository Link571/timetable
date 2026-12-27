# 课程表 · Timetable

[![Android CI](https://github.com/Link571/timetable/actions/workflows/android.yml/badge.svg?branch=master)](https://github.com/Link571/timetable/actions/workflows/android.yml)

一款面向学生的 Android 课程表应用。打开首页就能看到正在上的课，或者下一节课的时间和教室。课程数据保存在本机，无需注册账号。

**v2.3.2** · Android 7.0 及以上 · Java · Room · Material 3

[查看已发布版本](https://github.com/Link571/timetable/releases) · [更新日志](CHANGELOG.md) · [隐私说明](PRIVACY.md) · [反馈问题](https://github.com/Link571/timetable/issues)

| 校园晨光启动页 | 本周课表 | 深色模式 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/launch.png" width="240" alt="小芽日历与校园晨景"> | <img src="docs/screenshots/week.png" width="240" alt="浅色周课表，突出显示正在上的物理实验"> | <img src="docs/screenshots/night.png" width="240" alt="深色周课表"> |

截图来自 Android 16 模拟器，使用示例数据。

> **从 v2.3.0 或更早版本升级？** 由于应用包名已变更，请先在旧版中导出课表，确认新版导入成功后再卸载旧版。详见[旧版数据迁移](CHANGELOG.md#旧版数据迁移)。

## 开始使用

1. 首次打开时，点「创建第一个学期」，填写学期名称、教学周数和第一周的日期。应用会将日期对齐到该周周一。
2. 新建学期时点「设置每节课时间」，也可稍后进入「设置 → 课程时间设置」修改。周末有课时，在「设置 → 课表显示模式」打开「显示周末课程」。
3. 在「课表」里点空白时段，星期和开始节次会自动填好。输入课程名称和教室，选择结束节次及全周、单周、双周或自定义周次。
4. 左右滑动或点箭头切周，点周次标题直接跳转，点「今天」回到当前教学周。浏览其他周不会改变桌面小组件显示的今日课程。

## 排课与外观

- 在「设置 → 特殊日期安排」中选择单日或连续停课，也可让某天按另一日期的原课表上课。补课会替换目标日的课程，来源日不变。点已有安排可删除，课表、提醒和小组件会恢复原计划。
- 在课程表单的「周次安排」下方点「＋ 添加上课时间」，为同一课程设置其他星期、节次、教室与周次。保存前可点时段修改或移除。保存后各时段独立编辑。
- 在「设置 → 课表背景与外观」选择本地图片，调整背景强度、卡片不透明度、圆角和间距，或隐藏教室。点「恢复默认」可移除图片并重置外观。
- 特殊日期和外观仅保存在本机，不包含在单学期 JSON 导出中。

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
| 开启课前通知 | 在「设置」中开启上课提醒，允许通知并设置提前时间。未授予精确闹钟权限时，提醒可能延迟。 |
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

导出文件包含学期、课程、教师、教室、周次和备注等信息。作息时间与提醒设置由设备单独保存。换设备后请核对开学日期和各节课时间，分享文件前请检查私人备注。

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

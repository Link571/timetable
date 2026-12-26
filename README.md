# 课程表 · Timetable

一款面向学生的 Android 课程表应用。打开首页就能看到正在上的课，或者下一节课的时间和教室。课程数据保存在本机，无需注册账号。

**v2.2.0** · Android 7.0 及以上 · Java · Room · Material 3

[查看已发布版本](https://github.com/Link571/timetable/releases) · [反馈问题](https://github.com/Link571/timetable/issues)

| 校园晨光启动页 | 本周课表 | 深色模式 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/launch.png" width="240" alt="小芽日历与校园晨景"> | <img src="docs/screenshots/week.png" width="240" alt="浅色周课表，突出显示正在上的物理实验"> | <img src="docs/screenshots/night.png" width="240" alt="深色周课表"> |

## v2.2.0 更新

- 桌面小组件现可选择今日课程、明日课程和本周课表，深浅色跟随应用设置。
- 在「课表显示模式」中可开启「显示非本周课程」，同一时段优先显示本周课程。
- 新增字体设置，支持切换字体、滑动调整字号和实时预览。
- 优化学期管理、起始日期选择及课表复制与导入导出界面。
- 修复添加课程时面板展开卡顿、滑动删除课程后撤销按钮被底栏遮挡的问题。

## v2.1.1 更新

- 修复开启周末课程后无法左右滑动切换周次的问题。
- 修复部分平板点击「设置」时闪退的问题。宽屏下，设置菜单与详情并排显示，课程列表采用双列布局。
- 优化课程列表、添加与编辑课程、课程时间设置界面。课程卡片突出星期和节次，时间设置按上午、下午和晚课分组。

## v2.1.0 更新

| 设置首页 | 学期管理 |
| :---: | :---: |
| <img src="docs/screenshots/settings.png" width="240" alt="按课表、偏好设置和其他分组的设置首页"> | <img src="docs/screenshots/semesters.png" width="240" alt="学期卡片列表，当前学期带有蓝色描边和当前标签"> |

- **按学期管理作息**。每个学期可以单独设置节数和上下课时间。切换学期时，对应的作息也会一起切换。
- **分时段调整课程**。默认每节课 45 分钟，课间 10 分钟。上午、下午和晚课分别从 08:00、14:00 和 19:00 开始，均可手动修改。时间冲突时，确认后只顺延本时段的后续课程。若排不下，应用会提示手动调整，保留下一时段的开课时间。
- **自定义外观**。在「设置 → 主题」选择跟随系统、深色或浅色模式，搭配 17 种主题色、固定或悬浮底栏。液态玻璃提供「无」「标准」「极致」三档。启用后可在底栏横向拖动切换页面，Android 12 及以上支持硬件加速下的实时背景模糊。
- **修复导航与滚动问题**。首次添加课程后无需重启即可查看课表。从其他标签返回设置时会显示一级菜单。添加课程时可以从备注区滑回基本信息，保留已填内容。

截图来自 Android 16 模拟器，使用示例数据。

## 开始使用

1. 首次打开时，点「创建第一个学期」，填写学期名称、教学周数和第一周的日期。应用会将日期对齐到该周周一。
2. 新建学期时点「设置每节课时间」，也可稍后进入「设置 → 课程时间设置」修改。周末有课时，在「设置 → 课表显示模式」打开「显示周末课程」。
3. 在「课表」里点空白时段，星期和开始节次会自动填好。输入课程名称和教室，选择连课节数及全周、单周、双周或自定义周次。
4. 左右滑动或点箭头切周，点周次标题直接跳转，点「今天」回到当前教学周。浏览其他周不会改变桌面小组件显示的今日课程。

## 常用操作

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

## 复制与备份

进入「设置 → 复制与导入导出」，可复制当前学期、导出 JSON 或从 JSON 新建学期。复制和导入都会切换到新学期，原学期仍可从学期列表中选回。

导出文件包含学期、课程、教师、教室、周次和备注等信息。作息时间与提醒设置由设备单独保存。换设备后请核对开学日期和各节课时间，分享文件前请检查私人备注。

可以下载[示例课表](docs/example-semester.json)试用导入功能。示例从 2026 年 9 月 7 日开始，共 18 周，包含 11 条课程安排。导入后可编辑学期起始日期，或直接跳转到第 16 周查看截图中的双周课程。

## 从源码运行

使用 Android Studio 打开仓库根目录，安装 Android SDK Platform 35，使用 JDK 17 或兼容的 Android Studio 内置 JBR。等待 Gradle 同步完成后，选择 `app` 和 API 24 以上的模拟器或真机，点击 **Run**。

项目使用 Gradle Wrapper 8.10.2、Android Gradle Plugin 8.8.0，Java 源码兼容级别为 11。首次构建需要联网下载依赖。

在项目根目录执行以下 PowerShell 命令。macOS 或 Linux 下将 `.\gradlew.bat` 换成 `sh ./gradlew`。

```powershell
# 构建调试版，包名为 com.example.timetable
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

项目使用 XML 布局、View Binding 和 Navigation Component，页面通过 ViewModel 与 LiveData 观察 Room 中的课程数据。

- [周课表](app/src/main/java/com/example/timetable/ui/timetable) · 周次切换、连课布局、冲突课程及下一节提示
- [课程管理](app/src/main/java/com/example/timetable/ui/course) · 课程编辑、时段详情和搜索
- [设置与学期管理](app/src/main/java/com/example/timetable/ui/settings) · 学期切换、作息设置、主题偏好和版本检测
- [数据仓库](app/src/main/java/com/example/timetable/repository) · 学期与课程读写、单次调课、JSON 导入导出
- [提醒与日期工具](app/src/main/java/com/example/timetable/util) · 教学周计算、作息校验和闹钟安排
- [桌面小组件](app/src/main/java/com/example/timetable/ui/widget) · 今日课程列表和更新逻辑
- [本地单元测试](app/src/test) · [Android 仪器测试](app/src/androidTest)

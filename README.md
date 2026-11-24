# DecisionMate（选择困难症终结者）

第四组安卓课程项目。DecisionMate 围绕“今天吃什么”，使用 Kotlin 与 Jetpack Compose，实现本地规则选餐、附近选店和多人投票。

## 当前代码

- 首页：帮我决定、一起决定、排除不想要的。
- 用餐选项新增、编辑、删除、标签和明确标注的示例。
- 按标签和具体选项严格排除，再按本次偏好和已保存偏好评分；同分随机排序。
- 推荐理由、合格选项范围内换一个、接受并保存本地历史。
- 1—5 分评价、文字反馈保存、用户明确勾选的标签更新、偏好查看/调整/删除。
- 「我的 → 历史记录」保留已选餐食、选定的餐厅、筛选条件和反馈，删除历史会移除该反馈生成的偏好。
- 「推荐」按口味和高德评分排序附近餐厅。启用步骤见下文。

「一起决定」支持 2 至 8 人在同一台设备上轮流投票，也支持同一 Wi-Fi 内通过房间码跨手机投票。跨手机时，网络须允许设备互访，房主需要保持应用运行。

自然语言反馈理解及电影、活动、购物分类属于后续规划。

## 运行

用 Android Studio 打开本目录，等待 Gradle 同步，选择模拟器或已开启 USB 调试的安卓手机，运行 `app`。最低 Android 8.0（API 26）。需要安装 Android SDK Platform 37.0 和 Build Tools 36.0.0；首次同步需要联网下载依赖。

Mac 命令行示例：

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
bash ./gradlew assembleDebug testDebugUnitTest lintDebug
bash ./gradlew installDebug
```

默认调试 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

### 启用附近餐厅推荐

个人选餐和同屏投票可直接使用。附近推荐需要前台定位权限、网络及高德 Web 服务 Key。将自己的开发用 Key 写入 Gradle 用户目录的 `decisionmate.properties`，重新构建 Debug 版本。

```properties
AMAP_WEB_SERVICE_KEY=YOUR_AMAP_WEB_SERVICE_KEY
```

使用这项配置时，调试 APK 输出到 Gradle 用户目录下的 `decisionmate/android-app/outputs/apk/debug/`。请将 Key 留在本机配置中。

## 原始资料

仓库已有商业计划书保留原样。项目背景及未来规划参考该文件；早期英文介绍可在 Git 历史中查看。

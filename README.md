# 银耳的澎湃工具箱

给小米手机（HyperOS / 澎湃 OS）准备的小工具合集。本应用需要自行安装（sideload），没有上架应用商店。

目前有两个工具：

| 工具 | 作用 |
| --- | --- |
| 助理切换 | 切换「长按电源键」唤起的数字助理，附带控制中心磁贴「长按电源」 |
| 截图复制 | 截图后自动把截图放进剪贴板，到聊天框长按「粘贴」就能直接发 |

首页「关于」里可以检查更新。

## 助理切换

从独立应用 [助理切换](https://github.com/yinerx/assistant-toggle) 1.6.0 移植过来，用法不变：

1. 先打开并激活 [Shizuku](https://shizuku.rikka.app/)。重启手机后，需要重新激活 Shizuku。
2. 进入「助理切换」，按提示授权 Shizuku。
3. 按住列表右侧手柄拖动排序，点「保存」。保存后会立刻切到最上面的助理。
4. 把「长按电源」磁贴加到控制中心，点一下按保存的顺序轮换。

切换要改系统设置 `long_press_power_key` 和默认助理角色（`android.app.role.ASSISTANT`），这两项都需要 Shizuku。

## 截图复制

打开开关后，工具箱会启动一个前台服务（通知栏有一条常驻通知），监听相册里新出现的截图（`DCIM/Screenshots`、`Pictures/Screenshots` 等文件夹）。截图写完后，工具箱把它复制一份到自己的私有目录，再把这份文件的 `content://` 地址放进剪贴板。粘贴的 App 读剪贴板时，系统会自动给它临时读取权限。

- 只处理开启之后的新截图，以前的不会被翻出来。
- 一次来了好几张时，只把最新一张放进剪贴板。
- 截图还在写入（`IS_PENDING`）时不会被读到，写完才处理；文件大小还是 0 时会稍等重试。
- 开机后和应用更新后会自动重新启动服务（前提是开关开着、并允许了自启动）。
- 私有目录只保留最近 20 张副本。

Android 10 以后，后台应用不能**读**剪贴板，但可以**写**。在 Android 17 模拟器上验证过：工具箱在后台时截图，剪贴板会被换成这张截图。如果某个系统版本拒绝后台写入，服务会退而用一个透明的一次性界面在前台写入。

### HyperOS 必须设置的两项

澎湃 OS 会清理后台服务，在「截图复制」页面里有按钮直接跳过去：

1. **自启动**：打开。
2. **省电策略**：选「无限制」。

可选：在最近任务里按住工具箱的卡片，点锁形图标锁住。

装了 Shizuku 的话，可以点「用 Shizuku 一键放行」：自动授予读取图片和通知权限、加入电池优化白名单、允许后台运行、允许写剪贴板，并尝试打开小米自启动（`appops 10008`）。自启动和省电策略建议再到系统设置里确认一下。

## 从源码构建

需要 JDK 21 和 Android SDK（compileSdk 37）。

```bash
# 可选：配置签名。先把 keystore 放到 keystore/hyperos-toolbox.jks，再复制示例文件并填写密码。
# gradle.properties-local 已被 gitignore，不要提交。
cp gradle.properties-local.example gradle.properties-local

export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
```

产物在 `app/build/outputs/apk/release/`。没有配置签名时，Release 包是未签名的。签名也可以用环境变量 `HYPEROS_TOOLBOX_STORE_FILE`、`HYPEROS_TOOLBOX_STORE_PASSWORD`、`HYPEROS_TOOLBOX_KEY_ALIAS`、`HYPEROS_TOOLBOX_KEY_PASSWORD`。

## 发版与检查更新

1. 改 `app/build.gradle.kts` 里的 `versionCode`（加 1）和 `versionName`。
2. 运行 `scripts/release.sh "更新说明"`。它会构建签名 APK，生成 `latest.json`，然后用 `gh` 发布 Release，附件是 APK 和 `latest.json`。

App 检查更新时先读 `https://github.com/yinerx/hyperos-toolbox/releases/latest/download/latest.json`（普通文件下载，不受 GitHub 接口限流），失败时才用 `api.github.com/.../releases/latest` 兜底。是否有新版只比 `versionCode`。下载地址用 `latest.json` 里的 `downloadUrl`。新版必须用同一个签名，才能覆盖安装。

## 加新工具

1. 新建一个包和它的 Activity（参考 `screenshot/`），在 `AndroidManifest.xml` 里注册。
2. 在 `Tools.kt` 的 `Tools.all` 里加一项：标题、说明、图标、颜色、Activity、状态行。首页会自动多一张卡片。

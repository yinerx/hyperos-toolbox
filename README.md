# 银耳的澎湃工具箱

给小米手机（HyperOS / 澎湃 OS）准备的小工具合集。本应用需要自行安装（sideload），没有上架应用商店。

首页是设置列表，按功能分成五组：

| 分组 | 内容 |
| --- | --- |
| 状态栏 | 信号显示三选一：显示系统信号 / 叠放双卡信号（iOS 风格，上排 4 根竖条是卡 1，下排 4 个圆点是卡 2）/ 隐藏信号（可选同时隐藏 Wi-Fi） |
| 助理与快捷 | 切换「长按电源键」唤起的数字助理，附带控制中心磁贴「长按电源」 |
| 截图 | 截图后自动把截图放进剪贴板，到聊天框长按「粘贴」就能直接发 |
| 权限与服务 | 所有工具用到的权限都集中在这一页：Shizuku、修改安全设置、电话、无障碍、读取图片、通知、HyperOS 后台保活 |
| 关于与更新 | 版本号和检查更新 |

界面是薄荷色的「玻璃单选与透镜开关」风格：只有能点的控件（单选圆点、开关、按钮、顶栏按钮）是液态玻璃，分组卡片、文字和背景都是实色。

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

澎湃 OS 会清理后台服务，在「权限与服务」页面里有按钮直接跳过去：

1. **自启动**：打开。
2. **省电策略**：选「无限制」。

可选：在最近任务里按住工具箱的卡片，点锁形图标锁住。

装了 Shizuku 的话，可以在「权限与服务」里点「一键放行」：自动授予读取图片和通知权限、加入电池优化白名单、允许后台运行、允许写剪贴板，并尝试打开小米自启动（`appops 10008`）。自启动和省电策略建议再到系统设置里确认一下。

## 叠放双卡信号

不需要 root。原理：

1. 用 `settings put secure icon_blacklist <原值>,mobile` 隐藏系统自带的信号图标。改之前先读出原值并保存，关闭时原样写回。
2. 用一个无障碍服务在原来信号的位置画一个浮层（`TYPE_ACCESSIBILITY_OVERLAY`），每张卡的信号格数来自 `TelephonyManager`。小米状态栏显示的是 `miuiLevel`，工具箱优先用它，所以格数和系统一致。
3. 状态栏图标是白色还是黑色，靠截取状态栏右侧 Wi-Fi、电池那一小块来判断，跟着系统变。
4. 垂直位置也从这张截图里测：找出右侧 Wi-Fi、电池图标的上下边界，把叠放信号的中心对到它们的中心。小米 15 Pro 上系统图标会整体在两个高度之间切换（相差约 4px），这样两种情况都能对齐。测不到时按状态栏高度的 0.544 放。
5. 水平位置跟着右侧系统图标走：从状态栏的无障碍节点里找出右侧图标（网速文字、闹钟、Wi-Fi、电池等）里最左边的那个，把叠放信号放在它的左边留一点空隙。开关网速显示、出现或消失闹钟等图标时会自动跟随。找不到时用原来系统信号的位置。

需要的权限：

- **电话**（`READ_PHONE_STATE`）：读两张卡的信号。
- **修改安全设置**（`WRITE_SECURE_SETTINGS`）：用 Shizuku 授予一次即可，之后隐藏和恢复都不再依赖 Shizuku。也可以在电脑上执行 `adb shell pm grant com.yiner.hyperostoolbox android.permission.WRITE_SECURE_SETTINGS`。
- **无障碍服务**：选「叠放双卡信号」时工具箱会自己把服务加进已开启列表，不会动其它已开启的无障碍服务。

安全措施：关闭开关、点「恢复系统信号」、无障碍服务被关或被系统解绑、应用崩溃时，都会把 `icon_blacklist` 写回原值。另有看门狗大约每 15 分钟检查一次：功能已关或服务没在运行，就恢复系统信号。

已知限制：

- 横屏、全屏应用、锁屏、拉下通知栏或控制中心时，叠放信号会暂时隐藏。
- 位置按小米 15 Pro 实测，其它机型可能要在页面里微调。
- **卸载前请先点「恢复系统信号」**，否则系统信号会一直隐藏。万一忘了，重新安装再点一次恢复即可。

## 隐藏信号

只往 `icon_blacklist` 里加 `mobile`，把移动信号完全隐藏，不画任何图标，也不需要无障碍服务，只需要 `WRITE_SECURE_SETTINGS`。可选子开关「同时隐藏 Wi-Fi」（默认关）会再加一个 `wifi`，只是不显示图标，不会断开 Wi-Fi。

它和叠放双卡信号共用同一份原值记录。「状态栏」页里是一个三选一的单选列表：显示系统信号 / 叠放双卡信号 / 隐藏信号。选其中一个会先把另一个关掉并写回原值，再应用自己的改动；选「显示系统信号」就是原样恢复 `icon_blacklist` 原值。叠放的子选项（显示网络类型、位置微调、电话和无障碍状态）只在选了叠放时出现；「同时隐藏 Wi-Fi」只在选了隐藏信号时能用。

## 更新记录

- **1.2.0**：界面改成按功能分组的设置列表（状态栏 / 助理与快捷 / 截图 / 权限与服务 / 关于与更新），薄荷色玻璃控件；权限集中到「权限与服务」一页；三种信号显示方式合并成一个单选列表；新增「保持常亮」（控制中心磁贴，可选 10 分钟 / 30 分钟 / 1 小时 / 不限时）。助理与快捷里的三项各有自己的设置页。
- **1.1.2**：叠放双卡信号横向跟随右侧系统图标，开启「网速显示」后不再和网速文字重叠；新增工具「隐藏信号」。
- **1.1.1**：叠放双卡信号垂直对齐 Wi-Fi 和电池，上下两排间距更接近 iOS。
- **1.1.0**：新增叠放双卡信号。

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

1. 新建一个包和它的 Activity（参考 `screenshot/`），在 `AndroidManifest.xml` 里注册。页面用 `ui/Components.kt` 的 `ToolboxPage`、`SectionCard`、`ListRow` 搭。
2. 在 `MainActivity.kt` 的 `HomeScreen` 里对应分组加一行，状态写在 `HomeStatus.kt`。新权限放进 `permissions/` 的「权限与服务」页，不要在工具页里重复。
3. 玻璃只给控件用（`ui/Glass.kt`）：内容区不要盖玻璃。

界面截图测试：`./gradlew :app:testDebugUnitTest --tests '*UiScreenshotsTest*' -Pscreenshots=<输出目录>`，用 Robolectric 渲染假数据，不传参数时自动跳过。

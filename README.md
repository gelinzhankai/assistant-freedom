# Assistant Freedom

**[参见教程](docs/guide/README.md)**　以 ChatGPT 为例，按 ADB、Shizuku 或 LSPosed 查看 Redmi K70 实机图解。

面向 MIUI / HyperOS 的 Kotlin 应用。仅支持主用户。不同 ROM 对快捷键和自启动的限制可能不同。

**[ChatGPT 应用内设置](docs/guide/chatgpt.md)**　查看语音入口、语言、后台对话和默认助手的区别。

## v0.4.4 激活教程

三种模式均提供整屏截图。查看 [LSPosed 教程](docs/guide/lsposed.md)，按图从 KernelSU 打开管理器，启用模块并勾选「系统框架」和「超级小爱」。

首次打开或点首页右上角的模式标识后，每种模式右侧都有独立的「教程」。三份教程开头和首页「更多设置」里都能打开「ChatGPT 应用内设置教程」。查看教程不会切换模式。图文随安装包提供，可离线查看。

## 亮色主题

首页、首次选择、模式切换和授权对话框统一使用亮色主题。蓝色标记当前选择，深橙色提示待激活、待重启或配置异常。第三方助手图标沿用手机上的原图。

## 工作模式

首次打开时选择「ADB 首次激活」「Shizuku」或「LSPosed」。以后点首页右上角的模式标识即可切换。仅点选卡片不会修改系统设置。要退出，请在首页「更多设置」中停止接管电源键。

ADB 和 Shizuku 共用免 Root 功能，区别在于使用电脑命令还是手机授权。切换这两种方式会保留已有授权。激活前首页显示「待激活」，所选目标单独暂存，不会提前改动原 LSPosed 的目标。升级前已启用免 Root 的用户会看到「免 Root」标识，旧版没有记录授权途径，可点标识选择今后使用的方式。

## 免 Root 模式

1. 选择「ADB 首次激活」或「Shizuku」，进入首页选择语音助手。目标须提供受 `BIND_VOICE_INTERACTION` 保护的可用语音服务。Gemini 使用 Google 应用的语音服务，打开悬浮窗不等于自动进入 Live。
2. **先点助手列表下方的配置按钮**，以便备份原来的长按动作。Shizuku 模式请在手机上启动 Shizuku 后按提示授权。ADB 模式请在电脑上依次运行以下命令。

```sh
adb shell pm grant --user 0 io.github.assistantfreedom android.permission.WRITE_SECURE_SETTINGS
adb shell settings --user 0 put system long_press_power_key launch_google_search
```

3. 返回应用，点启用并确认应用设置。两条命令分开处理系统权限和 HyperOS 的电源键。只有授权时，普通应用仍可能无法修改厂商的电源键设置。若 ADB 被拒绝，请检查开发者选项中的「USB 调试（安全设置）」。
4. 在系统自启动管理里允许 Assistant Freedom 自启动，在目标助手权限中允许「后台弹出界面」。覆盖安装后请重新核对自启动。应用不会自动授予录音或弹窗权限。
5. 在已解锁桌面长按电源键验证。系统长按动作由 HyperOS 执行。切换受支持的语音服务无需重启或保持 ADB、Shizuku 在线。这里只修改 `assistant` 和 `voice_interaction_service`，不会替换系统角色持有者。

首次解锁后，应用收到 `BOOT_COMPLETED` 时检查目标、授权和系统设置。若服务被清空，或本次启动时系统把两项设置还原为已备份的助手配置，则重新应用所选服务。其他助手或快捷键发生变更时停止自动写入。强行停止应用或限制自启动可能导致收不到广播，打开应用会再检查一次。可用 `adb logcat -d -s AFRepair` 查看后台检查结果。

**退出与恢复**　卸载或撤销权限前请先停止接管，或切换到「LSPosed」。若配置时已备份原快捷键，请用 Shizuku 或应用显示的 ADB 命令还原，再返回应用完成退出。若提前手动配置了快捷键，原动作无法追溯，请按自己记下的原值恢复。退出后可用 `adb shell pm revoke --user 0 io.github.assistantfreedom android.permission.WRITE_SECURE_SETTINGS` 撤销安全设置写权限。该权限范围较大，请仅授予信任的构建。

## LSPosed 模式的原理

长按电源键由 `system_server` 中的 `PhoneWindowManager` 处理，不是普通应用能够监听的按键。AOSP 的标准行为 `power_button_long_press=5` 会进入系统 Assistant；但 HyperOS 可能直接调用超级小爱。KernelSU 脚本能改设置，却不能直接替换 Java 调用链。LSPosed 可以只在 `android` 与 `com.miui.voiceassist` 两个作用域中处理这条链路。

KernelSU 仍可作为设备的 root 方案，并通过 ZygiskNext 承载 LSPosed，但本项目本身是一个 APK，不是 KernelSU ZIP，也不修改 `/system`、`services.jar` 或小爱 APK。

## LSPosed 功能与版本记录

- 应用自身声明 `ACTION_ASSIST`，可以请求 Android 的 `ASSISTANT` 角色。
- 动态枚举设备上的 `ACTION_ASSIST` Activity；不会写死第三方应用内部 Activity 名。
- 对只有普通启动入口的应用，允许通过系统应用选择器选择并降级为打开 App。
- 在 Redmi K70 / HyperOS 3 上优先只 Hook 已验证的 `ShortCutActionsUtils.launchVoiceAssistant(String, Bundle)`，并严格过滤 `long_press_power_key`；只有找不到该入口时才回退到受限的 `PhoneWindowManager` 兼容 Hook。
- v0.1.1 起由 `system_server` 直接启动解析后的目标助手，避免被 HyperOS 的普通应用互相唤醒保护拦截。
- v0.1.2 增加 Redmi K70 HyperOS 3 实机确认的 `ShortCutActionsUtils.launchVoiceAssistant(String, Bundle)` 适配，并且只接管 `long_press_power_key`。
- v0.1.3 在目标应用拥有当前系统 `VoiceInteractionService` 时，改用系统会话入口显示真正的语音助手；仅在没有匹配语音服务时回退到普通 `ACTION_ASSIST`/启动器 Activity。
- v0.1.4 可在 HyperOS 重启后根据仍保留的 `assistant` 设置恢复被清空的 `voice_interaction_service`，并抑制同一次长按产生的重复触发。
- v0.2.0 提供黑灰原生设置界面、真实已安装应用图标、折叠动画，以及 Root 级“一键屏蔽/还原超级小爱”。该操作只停用主应用、代理和浮层，保留数据，不停用 `com.xiaomi.mibrain.speech`。
- v0.2.1 将 Gemini 选择映射到实际承载 Android Gemini 助手能力的 Google 应用语音服务；在长按时即时切换目标 `VoiceInteractionService`，因此 ChatGPT 与 Gemini 之间切换不需要重启。界面不再把 Google 重复显示为独立助手。
- v0.2.2 根据实机行为细化重启提示：切换目标助手仍即时生效；更改唤起方式、屏蔽或还原超级小爱后，顶部会持续显示对应的待重启原因。
- v0.2.3 修正“打开系统助手设置”：优先打开 Android 标准的“助手和语音输入”页面，不再把申请 Assistant Freedom 自身角色误当作系统助手列表。
- 可选阻止 `com.miui.voiceassist` 读取或写入 `power_wakeup=true`；该开关默认关闭。
- 配置或路由失败时放行原 ROM 逻辑，不接管 `powerLongPress`、`interceptPowerKeyDown`、短按电源或电源菜单。

## 能力分级

第三方应用是否能显示真正的语音浮层，取决于当前安装版本的 Manifest：

1. 有 `VoiceInteractionService`：可能提供完整语音会话或 Overlay。
2. 有 `ACTION_ASSIST` Activity：模块会显式发送标准 Assist Intent。
3. 只有 Launcher Activity：只能保证打开应用，不能保证自动进入语音、读取屏幕上下文或在锁屏上显示。

本模块不会给第三方应用伪造 `VoiceInteractionService`，也不会自动授予录音、无障碍、截图、短信或通话记录权限。

## 安装与启用 LSPosed 模式

1. 在 KernelSU 环境中安装并启用 ZygiskNext 与一个兼容的 LSPosed 实现；若设备已有可用的 LSPosed，无需额外安装 KernelSU 模块。
2. 安装构建出的 `AssistantFreedom-*.apk`。
3. 打开 Assistant Freedom，首次进入或点击右上角模式标识选择「LSPosed」，确认后在首页选择助手。
4. 需要修改系统默认助手时，点击「系统助手设置」再进入「数字助理应用」。
5. 如需完全停用超级小爱前端，在 KernelSU 中授予 Assistant Freedom 超级用户权限，再展开「超级小爱」点击「屏蔽超级小爱」。此操作可一键还原。
6. 在 LSPosed 中启用模块，作用域只选：
   - `系统框架（android / system）`
   - `com.miui.voiceassist`
7. 首次安装或升级模块后必须重启手机，让 LSPosed 将新 Hook 注入 `system_server`。日常切换目标助手不需要重启；更改唤起方式、屏蔽或还原超级小爱后需要按界面提示重启。

如果标准路由成功但重启后又被小爱抢回，先确认目标 ROM 确实使用 `power_wakeup`，再打开第二个兼容开关并重启小爱进程或手机。

## 安全边界与恢复

- 两个功能开关首次安装均为关闭。
- Hook 找不到、目标应用被卸载、Provider/XSharedPreferences 不可读或启动 Activity 失败时，保持原逻辑。
- Root 屏蔽只对固定白名单中的 `com.miui.voiceassist`、`com.miui.voiceassistProxy`、`com.miui.voiceassistoverlay` 执行 `pm disable-user --user 0`；还原只执行对应的 `pm enable --user 0`。不卸载、不清数据，也不触碰 `com.xiaomi.mibrain.speech`。
- OTA、HyperOS 或超级小爱更新后，应先关闭拦截并重新验证日志。
- 当前 MVP 只验证主用户场景；副用户/工作资料需要后续按用户分别保存配置和启动 Activity。
- 如果出现异常，先在 LSPosed 中禁用 Assistant Freedom 并重启。无法进入系统时，使用 KernelSU/LSPosed 官方安全模式禁用模块；不要通过替换系统框架文件救援。

## 真机取证

### v0.3.0 免 Root 路径

在 Redmi K70、HyperOS OS3.0.306.0.WNKCNXM 上用普通 ADB（UID 2000）完成初次配置，并在系统自启动管理中放行 Assistant Freedom。当前设备仍装有 KernelSU 和 LSPosed，超级小爱组件已停用。未在未解锁 Bootloader 的原厂设备上复现。

- 应用内将 ChatGPT 切换到 Gemini 再切回，两次系统语音服务都随之切换。按退出提示还原长按动作后，原助手和语音服务恢复到配置前的值。
- 同一次重启中，首次解锁前系统恢复了原助手并清空语音服务。解锁后两项设置的写入包均为 Assistant Freedom，系统已绑定 ChatGPT，使用记录中没有本次开机后打开应用主界面的记录。检查期间未通过 ADB 补写配置。
- 在解锁桌面用 ADB 模拟长按电源键 720 毫秒，系统日志记录了 `launch_google_search`。ChatGPT 语音助手获得窗口焦点，麦克风开始工作，退出后停止。此项只验证唤起和收音，不覆盖语音回复、锁屏操作或 Gemini Live。Shizuku 授权尚待独立验证。

### LSPosed 路径

已在 Redmi K70（`vermeer`）、HyperOS `OS3.0.306.0.WNKCNXM`、Android 16/API 36 上确认该 ROM 通过 `com.miui.server.input.util.ShortCutActionsUtils.launchVoiceAssistant(String, Bundle)` 启动助手，并由实体按键日志确认来源为 `long_press_power_key`。当前版本在该机优先只安装这一精确 Hook；其他机型或 OTA 版本仍需重新取证：

```powershell
adb shell getprop ro.build.version.incremental
adb shell getprop ro.miui.ui.version.name
adb shell getprop ro.build.version.sdk
adb shell settings --user 0 get secure assistant
adb shell settings --user 0 get secure voice_interaction_service
adb shell settings get global power_button_long_press
adb shell cmd role get-role-holders --user 0 android.app.role.ASSISTANT
adb shell cmd package query-activities --brief -a android.intent.action.ASSIST
adb shell cmd package query-services --brief -a android.service.voice.VoiceInteractionService
adb logcat -c
adb logcat | Select-String 'AssistantFreedom|PhoneWindowManager|voiceassist|launchAssist'
```

然后长按电源键一次。LSPosed 日志应出现：

```text
AssistantFreedom: Xiaomi ShortCutActionsUtils hook installed: launchVoiceAssistant
```

如果看不到精确 Hook 日志，模块才会尝试受限的 `PhoneWindowManager` 兼容入口。不要扩大到模糊匹配或直接 Hook 核心电源键方法，应基于该 ROM 的 `services.jar` / LSPosed 日志新增精确适配。

### 可选：冻结与恢复超级小爱入口

以下命令只停用当前用户中的主应用、代理与浮层，不卸载、不清数据：

```powershell
adb shell su -c "pm disable-user --user 0 com.miui.voiceassist"
adb shell su -c "pm disable-user --user 0 com.miui.voiceassistProxy"
adb shell su -c "pm disable-user --user 0 com.miui.voiceassistoverlay"
```

恢复：

```powershell
adb shell su -c "pm enable --user 0 com.miui.voiceassist"
adb shell su -c "pm enable --user 0 com.miui.voiceassistProxy"
adb shell su -c "pm enable --user 0 com.miui.voiceassistoverlay"
```

## 构建

需要 JDK 17+、Android SDK 35。Windows：

```powershell
.\build.ps1
```

构建脚本只在当前进程内使用 `PATH` 中的 Java，不修改系统级 `JAVA_HOME`；这台开发机的全局 `JAVA_HOME` 仍指向 Java 11，因此该局部选择是必要的。
项目路径含中文时，脚本会在构建期间临时映射一个空闲盘符，以绕过 AGP 在 Windows 测试 classpath 上的非 ASCII 路径问题，并在结束后自动解除映射。

该命令依次运行单元测试、Lint 和 Debug APK 构建，产物复制到 `dist/AssistantFreedom-v0.4.4-debug.apk`。也可单独运行：

```powershell
.\build.ps1 test
.\build.ps1 lint
.\build.ps1 assembleDebug
```

主要代码：

- `MainActivity`、`SettingsScreen` 负责原生交互、助手检测与模式切换。
- `Rootless`、`RepairReceiver`、`RepairPolicy` 负责备份、开机检查、按需修复与写入失败时回滚。
- `ShizukuSetup` 通过临时 UserService 执行授权与快捷键设置，完成后解除绑定。
- `XiaoAiRootManager`：固定白名单的可逆 Root 包状态管理。
- `AssistActivity`：验证目标，优先发 `ACTION_ASSIST`，否则启动用户选择的 Launcher。
- `hook/XposedInit`：`system_server` 与超级小爱进程的窄范围 Hook。
- `hook/HookPolicy`：精确方法名和返回类型策略。

## 参考

- [AOSP PhoneWindowManager](https://android.googlesource.com/platform/frameworks/base/+/android16-release/services/core/java/com/android/server/policy/PhoneWindowManager.java)
- [Android Assistant Role](https://source.android.com/docs/core/permissions/android-roles)
- [Google: Android 上由 Google 应用承载 Gemini 设备助手能力](https://support.google.com/gemini/answer/15235441)
- [Google: Gemini Live 使用方式与条件](https://support.google.com/gemini/answer/15274899)
- [KernelSU 模块与 Zygisk 边界](https://kernelsu.org/guide/module.html)
- [LSPosed Module Scope](https://github.com/LSPosed/LSPosed/wiki/Module-Scope)

## 许可证

Apache-2.0。详见 `LICENSE`。

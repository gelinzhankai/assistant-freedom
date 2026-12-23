# 用 ADB 激活 ChatGPT

准备一台电脑和一根能传数据的 USB 线。用手机主用户安装 Assistant Freedom 和 ChatGPT。先打开 ChatGPT 登录，确认能在应用内使用语音。已激活且能正常唤起时，无需重复授权。

[ChatGPT 应用内设置教程](chatgpt.md)

## 1　选择 ADB 首次激活

首次进入会看到工作模式选择页。已在首页时，先点右上角的模式标识。看完教程返回，点 ①「ADB 首次激活」卡片左侧，再点 ② 底部「继续配置 ADB」。图中手机已激活，按钮显示「切换到 ADB」。

![选择 ADB 首次激活卡片](figures/adb.png)

## 2　选 ChatGPT，先备份原按键

在「选择助手」里点 ChatGPT，确认下方写着「支持语音服务」。红框内出现蓝色勾选后，下滑点「查看 ADB 激活命令」。

![选择支持语音服务的 ChatGPT](figures/target.png)

请先打开这个命令窗口，应用会尝试记录原来的长按动作。提前改按键会导致原动作无法追溯。若已经显示「启用 ADB 模式」，可跳到第 5 步。

## 3　连接手机

在设置中进入「我的设备」→「全部参数与信息」，连续点系统版本号，直到提示开发者模式已开启。返回「设置」→「更多设置」→「开发者选项」，打开「USB 调试」。用数据线连接电脑，只在确认是自己的电脑后接受调试授权。

先只开图中 ①。若第 4 步提示没有权限授予或写入设置，再检查 ②「USB 调试（安全设置）」。它允许电脑修改权限，请只在可信电脑上临时开启。「USB 安装」无需调整。

![① USB 调试，② 仅在授权失败时检查 USB 调试（安全设置）](figures/usb.png)

## 4　在电脑上运行命令

[下载 Android SDK 平台工具](https://developer.android.com/tools/releases/platform-tools?hl=zh-cn)

解压后，打开含 adb.exe 的文件夹，在地址栏输入 cmd 并回车。只保留这一台手机连接，先运行下面的检查命令。

```sh
adb devices
```

应只有一行设备，末尾为 device。显示 unauthorized 时解锁手机确认授权。没有设备时换数据线或检查 USB 驱动。若用 PowerShell，在当前目录把 adb 写成 .\adb.exe。

确认第 2 步已打开命令窗口后，逐条运行应用显示的命令。第一条授予写入安全设置的权限，第二条将电源键长按交给系统助手。只给可信安装包授权。任意一条报错都先停下排查。

```sh
adb shell pm grant --user 0 io.github.assistantfreedom android.permission.WRITE_SECURE_SETTINGS
adb shell settings --user 0 put system long_press_power_key launch_google_search
```

## 5　回到手机点「应用」

关闭命令窗口，回到首页，点「启用 ADB 模式」→「应用」。若按钮没更新，离开应用再返回一次。确认页面不再显示「待激活」。现在可以拔线，关闭临时开启的调试开关。

下图为已激活设备的确认窗口。首次激活时标题为「启用 ADB 模式」，同样点右下角「应用」。

![确认应用设置](figures/apply.png)

[下一步：检查权限并试用 ChatGPT](check.md)

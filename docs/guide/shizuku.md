# 用 Shizuku 激活 ChatGPT

适合想在手机上授权的用户。使用手机主用户安装 Assistant Freedom、ChatGPT 和 Shizuku，先登录 ChatGPT 并试用语音。Shizuku 已显示「正在运行」时直接看第 3 步。

[ChatGPT 应用内设置教程](chatgpt.md)

## 1　选择 Shizuku

首次进入会看到工作模式选择页，也可从首页右上角的模式标识进入。看完教程返回，点 ①「Shizuku」卡片左侧，再点 ② 底部「继续配置 Shizuku」。图中手机已激活，按钮显示「切换到 Shizuku」。

![选择 Shizuku 卡片](figures/shizuku.png)

## 2　用无线调试启动 Shizuku

Android 11 及以上可以这样操作。连接可信 WLAN，允许 Shizuku 显示通知。在手机「设置」→「我的设备」→「全部参数与信息」里连续点系统版本号，开启开发者模式。

进入「设置」→「更多设置」→「开发者选项」，打开 ①「USB 调试」，再点 ②「无线调试」并打开开关。

![进入无线调试](figures/wifi.png)

打开 Shizuku，在「通过无线调试启动」区域点「配对」。回到系统「无线调试」，点「使用配对码配对设备」。在 Shizuku 的配对通知里填入手机显示的配对码。不要把配对码发给其他人。

配对完成后回到 Shizuku 点「启动」。看到「正在运行」再继续。已经配对的设备通常只需再次启动服务。

[查看 Shizuku 官方启动与配对说明](https://shizuku.rikka.app/zh-hans/guide/setup/)

## 3　选择 ChatGPT 并授权

在 Assistant Freedom 首页点 ChatGPT，确认下方写着「支持语音服务」。点列表下的「通过 Shizuku 授权」→「用 Shizuku」。在授权窗口核对申请方是 Assistant Freedom，再允许。

![点选 ChatGPT](figures/target.png)

应用会先尝试备份电源键动作，再请求写入安全设置和修改长按动作。若已显示「启用 Shizuku 模式」，说明现有授权可用，直接继续。

## 4　确认应用，检查结果

在确认窗口点「应用」。若授权完成后没有弹窗，返回首页点「启用 Shizuku 模式」。如果报权限不足，先确认 Shizuku 正在运行、已授权本应用。小米设备还可检查开发者选项内的「USB 调试（安全设置）」。

![小米设备授权失败时检查安全设置](figures/secure.png)

激活成功后可以关闭无线调试和临时开启的其他调试开关，日常唤起不需要 Shizuku 常驻。以后还原快捷键时可能要重新启动 Shizuku。

下图为已激活设备的确认窗口。首次激活时标题为「启用 Shizuku 模式」，同样点右下角「应用」。

![确认应用设置](figures/apply.png)

[下一步：检查权限并试用 ChatGPT](check.md)

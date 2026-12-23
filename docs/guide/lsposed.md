# 用 LSPosed 转发给 ChatGPT

适合已经安装并能正常使用 LSPosed 的手机。若没有可用的框架，优先看 ADB 或 Shizuku 教程。请用主用户操作，先安装并登录 ChatGPT，试用应用内语音。

[ChatGPT 应用内设置教程](chatgpt.md)

## 1　选择 LSPosed

打开 Assistant Freedom，首次进入或点首页右上角模式标识。返回选择页后，点 LSPosed 卡片左侧，再点「启用 LSPosed 模式」或「切换到 LSPosed」。

![选择 LSPosed 卡片](figures/lsposed.png)

从免 Root 模式切换时，如出现「还原快捷键」，先用 Shizuku 还原，或按弹窗给出的命令还原后返回应用。不要用别人的按键值代替本机备份。

## 2　选定目标助手

点 ChatGPT，确认出现蓝色勾选。若目标只提供「应用入口」，长按可能只会打开应用。希望直接进入语音时，优先选择标有「支持语音服务」的版本。

![选择 ChatGPT](figures/target.png)

## 3　到 LSPosed 管理器启用模块

打开 LSPosed 管理器 →「模块」→「Assistant Freedom」，打开模块开关。只勾选下面两个作用域。若列表隐藏系统应用，请在筛选菜单中显示系统应用后再查找。

系统框架（android，也可能显示为 system）

超级小爱（com.miui.voiceassist）

ChatGPT 是要唤起的目标，无需勾选为作用域。无需为此执行免 Root 的 ADB 授权命令，也无需屏蔽超级小爱。

## 4　重启后验证

保存工作，手动重启手机并首次解锁。首次启用、更新模块或修改作用域后，需要重启才能让系统加载模块。日常切换目标助手通常不用重启。

若仍唤起小爱，核对框架是否运行、模块是否启用、两个作用域是否勾选，以及当前 ROM 是否兼容。出现异常时，在 LSPosed 中关闭模块并重启。

[下一步：检查权限并试用 ChatGPT](check.md)

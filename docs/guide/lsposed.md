# 用 LSPosed 转发给 ChatGPT

适合已经安装并能正常使用 LSPosed 的手机。若没有可用的框架，优先看 ADB 或 Shizuku 教程。请用主用户操作，先安装并登录 ChatGPT，试用应用内语音。

[ChatGPT 应用内设置教程](chatgpt.md)

## 1　选择 LSPosed

首次打开 Assistant Freedom 会显示工作模式。已在首页时，点右上角的模式标识。看完教程返回，点 ① LSPosed 卡片左侧，再点 ② 底部按钮。首次显示「启用 LSPosed 模式」，图中已用其他方式激活，显示「切换到 LSPosed」。

![选择 LSPosed 卡片](figures/lsposed.png)

从免 Root 模式切换时，如出现「还原快捷键」，先用 Shizuku 还原，或按弹窗给出的命令还原后返回应用。不要用别人的按键值代替本机备份。

## 2　选定目标助手

点 ChatGPT，确认出现蓝色勾选。若目标只提供「应用入口」，长按可能只会打开应用。希望直接进入语音时，优先选择标有「支持语音服务」的版本。

![选择 ChatGPT](figures/target.png)

## 3　从 KernelSU 打开 LSPosed

如果已经打开 LSPosed 管理器，直接看第 4 步。下面用这台 K70 上的 KernelSU 和 LSPosed 2.2.1 演示。

在 KernelSU 底部点 ①「模块」，向下找到 LSPosed。点该卡片左下角 ② 黑色三角形「执行」，即可打开管理器。右上角的开关和右下角的「更新」都不用动。

![在 KernelSU 模块页点 LSPosed 卡片左下角的三角形](figures/ksu-module.png)

## 4　找到 Assistant Freedom 模块

在 LSPosed「概览」页确认顶部显示「已激活」，再点底部拼图图标「模块」。如果框架未激活，先检查 LSPosed 的安装和运行状态。

![在 LSPosed 概览页点底部的模块](figures/lsp-home.png)

在模块页选 ①「机主」，点 ②「Assistant Freedom」卡片。只有一个用户时可能没有「机主」标签，直接点模块名称即可。

![在机主的模块列表中打开 Assistant Freedom](figures/lsp-modules.png)

## 5　启用模块，只勾选两个作用域

作用域决定 LSPosed 会把模块加载到哪些进程。按下图核对三处，右侧已经显示蓝色对勾的项目不用再点，否则会取消勾选。

① 打开「启用模块」。开关变蓝、滑块在右侧就已开启。

② 找到「系统框架」，点最右侧的灰色圆圈，直到出现蓝色对勾。这台手机的副标题是 system，模块配置中对应 android。

③ 同样勾选「超级小爱」。用下方的包名 com.miui.voiceassist 核对，避免选到同名应用。

![① 启用模块，② 勾选系统框架，③ 勾选超级小爱，保留两项蓝色对勾](figures/lsp-scope.png)

如果找不到这两项，先检查右上角的筛选设置是否隐藏了系统应用，再用搜索框查找。ChatGPT 是要唤起的目标，在第 2 步选好即可。作用域里无需勾选 ChatGPT 或其他应用，也无需执行 ADB 授权命令或屏蔽超级小爱。

## 6　重启后验证

保存工作，手动重启手机并首次解锁。首次启用、更新模块或修改作用域后，需要重启才能让系统加载模块。日常切换目标助手通常不用重启。

若仍唤起小爱，核对框架是否运行、模块是否启用、两个作用域是否勾选，以及当前 ROM 是否兼容。出现异常时，在 LSPosed 中关闭模块并重启。

[查看 LSPosed 官方说明](https://github.com/LSPosed/LSPosed)

[下一步：检查权限并试用 ChatGPT](check.md)

# 检查权限并试用 ChatGPT

以下是 Redmi K70 的中文系统界面。自启动属于 Assistant Freedom，后台弹出和麦克风属于 ChatGPT。请先看清应用名称，已打开的开关不用再点。

## 允许 Assistant Freedom 自启动

使用 ADB 或 Shizuku 时，长按桌面上的 Assistant Freedom 图标 →「应用信息」，打开「自启动」。这样应用才能在重启并首次解锁后检查语音服务。使用 LSPosed 时可直接看下一步。

![Assistant Freedom 应用信息里的自启动](figures/auto.png)

## 允许 ChatGPT 在后台显示界面

长按桌面上的 ChatGPT 图标 →「应用信息」→「权限管理」。也可从系统「设置」→「应用设置」→「应用管理」搜索 ChatGPT。

![ChatGPT 应用信息里的权限管理](figures/gpt.png)

向下找到「其他权限」，点进去。

![进入其他权限](figures/other.png)

向下滑动，点「后台弹出界面」。

![后台弹出界面这一行](figures/background.png)

选择「始终允许」，右侧应出现蓝色对勾。这项权限允许从后台打开界面，只授予你信任的助手。

![后台弹出界面选择始终允许](figures/popup.png)

## 允许 ChatGPT 使用麦克风

返回 ChatGPT 的「权限管理」首页，点「麦克风」。

![进入麦克风设置](figures/mic-entry.png)

选择「仅在使用中允许」。若可以弹出界面却听不到说话，先确认系统没有全局禁用麦克风，再在 ChatGPT 内试一次语音。

![麦克风选择仅在使用中允许](figures/mic.png)

## 试一次长按

[先在 ChatGPT 应用内试语音](chatgpt.md)

打开 Assistant Freedom，确认「目标助手」为 ChatGPT。若显示「待激活」或待重启提示，先完成对应步骤。

![确认目标助手](figures/ready.png)

回到已解锁的桌面，长按电源键约 0.5 秒后松手。看到 ChatGPT 语音界面后，可以说“请回答今天星期几”。能打开、听见你说话并得到回复，才算完整通过。锁屏唤起不在此测试范围内。

## 遇到问题

找不到 ChatGPT　先打开并登录官方应用，再返回助手列表刷新。如果没有可用语音服务，ADB 和 Shizuku 模式无法选择它。

重启后失效　免 Root 用户检查自启动，解锁后再打开 Assistant Freedom。确认继续使用 ChatGPT 时才点「重新应用设置」→「应用」。若提示重新授权，按原方式恢复授权。LSPosed 用户检查模块和作用域。

![免 Root 模式的重新应用设置](figures/reapply.png)

核对所选助手无误后，再点右下角「应用」。首次激活时，弹窗标题会显示所选模式。

![核对后点击右下角的应用](figures/apply.png)

弹出了界面但没有回复　打开 ChatGPT 本身测试语音、网络及麦克风权限。若长按完全没有界面，先看「后台弹出界面」和当前工作模式。

## 退出、还原与卸载

在卸载或撤销权限之前，打开首页「更多设置」→「停止接管电源键」。若仍在配置中，点「退出配置并停止接管」。确认后按提示操作。

![停止接管电源键](figures/restore.png)

免 Root 模式若提示「还原快捷键」，使用 Shizuku 或执行应用显示的本机还原命令，然后返回应用完成退出。没有原始备份时，按自己记录的原值恢复。确认已退出后，才可按需用电脑撤销授权。

```sh
adb shell pm revoke --user 0 io.github.assistantfreedom android.permission.WRITE_SECURE_SETTINGS
```

LSPosed 用户还应关闭模块并重启。如果曾单独屏蔽超级小爱，退出不会自动还原它，需要时在「超级小爱」中点「还原超级小爱」。

[返回教程目录](README.md)

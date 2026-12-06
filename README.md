# projector-night-mode

面向 Android 投影仪亮度调整工具，解决投影仪最低亮度在夜间依然过亮的问题，使用此app可进一步降低最低亮度。

在系统亮度之上叠加一层可调的软件遮罩：**系统亮度**控制投影仪自身的光，**夜间亮度**控制遮罩后的最终亮度。App 只调亮度，不做任何颜色 / RGB 校正。

> 软件遮罩部分理论上适用于任何 Android 设备；**硬件亮度控制目前仅在 X7D Ultra 上验证**。

## 界面

![主界面](docs/screenshot-main.png)

## 功能

- **系统亮度 1–10**：直接控制投影仪硬件亮度（Amlogic 模式 2 + 主电流）
- **夜间亮度 10–100%**：在系统亮度上叠加软件遮罩；100% = 不遮罩，10% = 80% 遮罩
- **还原系统亮度**：一键把夜间亮度设为 100%，系统亮度不变
- 打开 App 时立即应用上次保存的亮度

## 兼容性

硬件亮度控制依赖：

- `/sys/class/aml_projector/brightness`
- `/sys/class/aml_projector/ledmaincurrent`

要求：

- Amlogic 投影仪，且存在上述节点
- SELinux 为 Permissive，或节点对 App 可写
- Android 12+（`minSdk 31`）

找不到节点时自动退化为**仅软件遮罩**，并隐藏系统亮度控制。

## 原理

- 系统亮度使用厂商标准模式 2，写主电流 1–10；不写 RGB，保留系统在该亮度下的原生颜色
- 夜间亮度是 `TYPE_APPLICATION_OVERLAY` 全屏黑色遮罩：`遮罩 = (100 - 夜间亮度) × 0.8`
- 系统亮度和夜间亮度都处于标准状态（1 和 100%）时，服务自动退出
- 驱动切换模式后会异步重置电流，代码采用两次写入保证稳定

## 关于开机 / 唤醒自动恢复

**本 App 不支持开机或待机唤醒自动恢复。** 这是由设备行为决定的：

- 遥控器开关机是**待机/唤醒**，不是完整 Android 重启，系统不会发送 `BOOT_COMPLETED`
- 待机时系统会杀掉第三方 App 进程
- 待机唤醒后，后台启动前台服务会被系统的 app op 拦截（`startForegroundService not allowed due to app op`）
- `ACTION_SCREEN_ON` 只能用运行时接收器监听，进程被杀后无法接收

因此 App 打开时会立即应用上次保存的亮度；这是当前设备上可靠的行为。

## 下载

直接下载 APK：[projector-night-mode-v1.0.0.apk](https://github.com/vipwil/projector-night-mode/releases/download/v1.0.0/projector-night-mode-v1.0.0.apk)

或前往 [Releases](https://github.com/vipwil/projector-night-mode/releases/latest) 页面。

> APK 使用调试签名，仅用于侧载；如果已安装旧版且签名不同，需要先卸载。

## 构建

依赖：

- Android SDK（build-tools `34.0.0`，platform `android-34`）
- JDK 17

```bash
./build.sh
# 输出 build/nightmode.apk
```

首次运行会生成 `debug.keystore`，仅供本地测试，**不要提交**。

## 安装

```bash
adb connect <投影仪IP>:5555
adb push build/nightmode.apk /data/local/tmp/nightmode.apk
adb shell pm install -r /data/local/tmp/nightmode.apk
adb shell appops set com.wil.nightmode SYSTEM_ALERT_WINDOW allow
adb shell am start -n com.wil.nightmode/.MainActivity
```

> 提示：在本机型上，`adb install` 的增量安装可能导致投影仪重启，建议使用上面的 `push + pm install`。

## 使用

- **系统亮度**：投影仪自身亮度，1–10
- **夜间亮度**：遮罩后的最终亮度，10–100%
- **还原系统亮度**：关闭遮罩，回到当前系统亮度
- 焦点所在行会显示一行对应说明

遥控器：上下切换行，左右调节，确定执行，返回退出。

## 已知问题

- 低夜间亮度时，遮罩会把 App 自己的界面也压暗（当前设计选择：所见即所得）
- 不支持开机/待机唤醒自动恢复（原因见上）
- 仅验证 OBE X7D Ultra；其他机型请先用下面的检测命令确认节点存在

## 兼容性检测

```bash
ls /sys/class/aml_projector/
cat /sys/class/aml_projector/brightness
cat /sys/class/aml_projector/ledmaincurrent
getenforce
```

## 免责声明

本工具会写入投影仪 sysfs 节点，可能导致亮度异常或设备不稳定。请自行评估风险，作者不承担任何损失责任。

## License

MIT

# projector-night-mode

面向 **大眼橙 X7D Ultra（OBE_X7D_Ultra）** 的 Android 投影仪夜间模式工具。

通过直接写入 Amlogic 投影仪驱动的 sysfs 节点降低光源亮度，再叠加可调的全屏遮罩；界面按遥控器操作设计。

> 软件遮罩部分理论上适用于任何 Android 设备；**硬件降档部分目前仅在 X7D Ultra 上验证**。

## 界面

![标准模式](docs/screenshot-standard.png)

![夜间模式](docs/screenshot-night.png)

## 功能

- 模式：**标准 / 夜间 / 自定义**
- 亮度滑杆：**100% = 不压暗，0% = 最暗（80% 黑色遮罩）**
- RGB 三路微调（0–10），实时生效
- 遥控器焦点高亮：金色描边 + `▶`（焦点）/ `●`（当前模式）
- 开机自启，恢复上次状态
- 后台每 60 秒**只读**检查硬件，被厂商改走才纠正（不会周期性闪烁）

## 兼容性

硬件控制依赖以下节点：

- `/sys/class/aml_projector/brightness`
- `/sys/class/aml_projector/ledmaincurrent`
- `/sys/class/aml_projector/ledcurrent_r`
- `/sys/class/aml_projector/ledcurrent_g`
- `/sys/class/aml_projector/ledcurrent_b`

要求：

- Amlogic 投影仪，且存在上述节点
- SELinux 为 Permissive，或节点对 App 可写
- Android 12+（`minSdk 31`；其他版本可自行调整后测试）

其他平台（MStar、海思、瑞芯微、全志等）不能直接使用，需要适配各自的亮度接口。欢迎提交其他机型的适配。

## 原理

- `brightness` 是厂商预设模式：`1` = 高亮，`2` = 标准，`3` = 低亮，`4` = 自定义（实测）
- 夜间档使用模式 `3`，并写入 RGB `10/5/10` 去除偏绿
- 驱动在切换模式后会异步重置电流，代码采用两次写入保证稳定
- 遮罩是 `TYPE_APPLICATION_OVERLAY` 全屏黑色窗口，不接收触摸、不获取焦点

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

- 在 Aerial 等桌面找到「夜间模式」
- 左栏选模式，右栏调亮度与 RGB
- 「标准」会恢复厂商最低亮度并清除遮罩，相当于完全关闭

## 已知问题

- 当前左右布局中，滑块聚焦时左右键用于调值，返回左栏的操作还不够顺手（上键/返回键方案在计划中）
- 开机自启已实现，但尚未在真实重启场景下验证
- 仅验证 OBE X7D Ultra；其他机型请先用下面的检测命令确认节点存在

## 兼容性检测

```bash
ls /sys/class/aml_projector/
cat /sys/class/aml_projector/brightness
getenforce
```

## 免责声明

本工具直接写入投影仪 sysfs 节点，可能导致亮度异常、色彩偏移或设备不稳定。请自行评估风险，作者不承担任何损失责任。

## License

MIT

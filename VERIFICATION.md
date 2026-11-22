# 构建与验证记录

日期：2026-11-22（Asia/Shanghai）

## 交付物

- 文件：`dist/XM5-Spatial-Assistant-v0.2.0-debug.apk`
- 包名：`com.xm5.spatial`
- 版本：`0.2.0`（versionCode 2）
- 大小：2,464,991 字节
- SHA-256：`E6D0B89ACD42E8EDCE7B4A47AD573568DCAF0A4CF4D4B876155F874CB2C621E4`
- 签名：Android Debug 证书；`apksigner verify` 通过。仅用于个人测试，不是商店发布签名。

## 已完成的本地验证

- `:app:assembleDebug`：通过。
- `:app:testDebugUnitTest`：2 个测试类共 6 个测试，0 failure，0 error。
  - 头部跟踪模式文本映射；
  - 蓝牙输出类型识别；
  - 仅匹配 WF-1000XM5，拒绝 WH-1000XM5、笼统 XM5 和 XM4；
  - 独立头部跟踪开关的开启、关闭、厂商模式和不可信报告解析。
- `:app:lintDebug`：通过，0 error。剩余 3 个非阻断警告，分别为 Gradle 补丁版本、AndroidX Annotation 新版本提示和备份属性版本提示。
- APK 权限：仅 `BLUETOOTH_CONNECT` 和 Shizuku `API_V23`；无 `INTERNET`。
- 源码检查：无 `su`、`ProcessBuilder`、`Runtime.exec` 或 hidraw 读取。
- 无 Root 防护：App 端检查 `Shizuku.getUid()==2000`，服务端再次检查 `Process.myUid()==2000`。
- 设备防护：仅操作名称明确匹配 WF-1000XM5 的候选，不退回其他耳机或输出。
- 状态防护：开关以系统回读为准，设置后短暂重试，失败时恢复实际状态。

## 真机验证记录

设备：小米 15（24129PN74C）、HyperOS 4、Android 17；耳机：WF-1000XM5，固件 6.1.0。

v0.1.0 已确认：

- Spatializer 支持等级为 MULTICHANNEL；
- 空间音频开关与当前输出可用性均为“是”；
- WF-1000XM5 / Bluetooth A2DP 已关联头 tracker；
- 头 tracker 已开启，头部跟踪当前可用；
- 当前跟踪模式可进入 RELATIVE_WORLD，支持模式为 [1]。

v0.2.0 已安装到同一设备，用户手动确认两个独立开关按钮有效。

## 结果解释边界

- 必须先执行普通检测和 Shizuku 深度检测。
- 查询失败返回 `INCONCLUSIVE`，不能当成确认不支持。
- 头部跟踪的 `DEVICE_SETTING_VERIFIED` 仍带有 `ROUTE_VERIFICATION=LIMITED`，需实际播放确认音频路由和效果。
- 只有公开头部传感器检测通过后，才应继续开发无 Root 独立空间播放器。

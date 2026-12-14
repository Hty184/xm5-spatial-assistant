# 构建与验证记录

## v0.4.4 世界相对模式声场校正修复（2026-12-14）

- 真机报告显示支持模式为 `[1]`，请求/回读均为 `RELATIVE_WORLD`，但声场校正结果是“恢复零变换”。根因是 v0.4.3 只在模式 2（`RELATIVE_DEVICE`）应用 180°变换。
- 现模式 1 和模式 2 均会按校正开关请求 `[0, 0, 0, 0, 0, π]`；关闭校正或跟踪时请求零变换，重新居中后重新提交当前变换。
- Android `Spatializer.setGlobalTransform()` 接受相对设备或世界的声场姿态，最后三个浮点数是旋转向量；AOSP 头部跟踪坐标的 Z 轴竖直，绕 Z 轴旋转即 yaw。该接口没有变换回读，系统收到调用仍不能证明声场方向已经正确。[AOSP Spatializer.java](https://android.googlesource.com/platform/frameworks/base/%2B/6ce44c47fe81/media/java/android/media/Spatializer.java)；[AOSP QuaternionUtil.h](https://android.googlesource.com/platform/frameworks/av/%2B/d9a58d33c3/media/libheadtracking/include/media/QuaternionUtil.h)
- Shizuku 用户服务版本更新到 9、tag 更新到 `xm5_audio_v5`，便于装载新服务实现。
- `:app:assembleDebug` 构建通过。APK：883,035 字节；SHA-256 `DAD6F858A4637E0EF1DBEF4A2952DE8E2697F59E615E83220FBF389306E9637A`；包名 `com.xm5.spatial`，versionCode 9，versionName 0.4.4。
- `apksigner verify --print-certs` 通过；证书 SHA-256 `547B7B1CF9E843993192EA31F8E3F61B7637251FD95566CCF75F4E5987C304F8`，与 v0.4.0/v0.4.2 相同；从签名机制上可以覆盖这些版本，但本次发布要求先卸载旧版后全新安装。
- 已生成完整源码包；未包含签名 keystore 或本机 `local.properties`。
- 用户已在目标设备上安装 v0.4.4 并实听确认声源方向问题已解决。该结果验证了此设备的 `RELATIVE_WORLD` + WF-1000XM5 组合；本次不运行单元测试或 lint。
- 发布安装要求：安装 v0.4.4 前必须先卸载手机上已安装的旧版 App，再安装本版 APK；旧版的本地偏好设置会被清除。该要求已写入 README、CHANGELOG 和 GitHub Release 说明。

## v0.4.3 手机前方声场校正

- 开启头部跟踪时，如请求并选择 `RELATIVE_DEVICE` 且校正开关开启，调用 `Spatializer.setGlobalTransform()` 请求 `[0, 0, 0, 0, 0, π]` screen-to-stage 变换；不开启或模式不是相对设备时请求零变换。
- 关闭头部跟踪时请求零变换；重新居中后重新应用当前校正选择。
- 此变换是系统全局 Spatializer 状态，可能影响其他正在空间化的音频；关闭头部跟踪会尝试恢复零变换。
- AOSP 文档说明全局变换由平移向量和旋转向量组成，头部追踪坐标中 Z 为竖直轴、yaw 绕 Z 旋转。系统 API 没有变换回读。
- `:app:assembleDebug` 构建通过。APK：933,992 字节；SHA-256 `ACC53C26CB8A54D2D49B782EC390997BF2FF695E0B7C67196E8B33F7C95D1F86`；debug 证书 SHA-256 `547B7B1CF9E843993192EA31F8E3F61B7637251FD95566CCF75F4E5987C304F8`，与 v0.4.0 APK 相同。
- 本次未运行单元测试或 lint。用户在 v0.4.2 真机测试反馈声源仍在头后；v0.4.3 的旋转校正需同一手机、耳机和音源复测确认。

## v0.4.2 安装签名与手机方向模式调整

- debug 构建可使用项目本地 `.android/debug.keystore`；该目录保持 Git 忽略，私钥不提交。
- 原头部跟踪代码在两种标准模式均受支持时优先选 `RELATIVE_WORLD`。现优先选择 `RELATIVE_DEVICE`（Android 将其映射为相对设备/屏幕参考），仅在设备不支持时回退到 `RELATIVE_WORLD`。
- 控制结果显示请求的跟踪模式与系统回读模式，方向诊断引导用户将手机屏幕朝向自己并重新居中。
- `:app:assembleDebug` 构建通过。APK：881,943 字节；SHA-256 `9FCF71E9059B93C3B2014E3050D27C58C4F77AFA619C9543E81E75A6B254C3B8`；debug 证书 SHA-256 `547B7B1CF9E843993192EA31F8E3F61B7637251FD95566CCF75F4E5987C304F8`，与 v0.4.0 APK 相同。
- 本次未运行单元测试或 lint。
- 真机尚未复测；需确认 HyperOS/耳机组合是否接受屏幕相对模式，以及声场是否回到手机前方。
- 发布安装要求：安装 v0.4.2 前必须先卸载手机上已安装的旧版 App，再安装本版 APK；旧版的本地偏好设置会被清除。该要求已写入 README、CHANGELOG 和 GitHub Release 说明。

日期：2026-12-14（Asia/Shanghai）

## v0.4.0 本地交付物

- 文件：`dist/XM5-Spatial-Assistant-v0.4.0-debug.apk`
- 包名：`com.xm5.spatial`（仅为兼容既有安装，功能已扩展到 WF/WH-1000X 系列）
- 版本：`0.4.0`（versionCode 5）
- 大小：930,355 字节
- SHA-256：`F045F5A7790F26B8D0B3085D6D95C045824A90FDB86BCDC60D7D2A24104EB6F3`
- 签名：Android Debug 证书；`apksigner verify` 通过，仅用于个人测试。
- 已安装到手机；源码与 APK 作为 v0.4.0 版本交付。

## 通用化内容

- 支持 WF-1000X/M 与 WH-1000X/M 系列名称匹配，包括原始 1000X 和各 M 后缀型号。
- 设备必须同时通过名称匹配和 `hasHeadTracker()`；老型号可安装和诊断，但不伪造头部跟踪能力。
- 多个索尼目标并存时拒绝任选设备，避免误操作。
- 基础界面兼容 Android 8.0+（API 26）；Spatializer 与 Shizuku 系统控制仅在受支持版本加载，旧版本返回明确提示。
- 去除 XM5 与 HyperOS 专属提示；其他 ROM 无法读取的 dump 字段显示未知，不输出原始错误内容。

## 状态 bug 修复

- 开关只表示所选索尼设备的偏好，不再被暂停播放、路由变化或暂时 DISABLED 强制改成关闭。
- 当前输出可用性、当前跟踪模式和设备偏好分开显示。
- 多输出报告按设备块解析，多个索尼目标不合并状态。
- 返回前台自动做只读复核；设备与 Spatializer 状态变化会刷新公开快照。
- 自动恢复可选且默认关闭，仅保存已确认状态；状态未知或读取失败时不允许写入默认偏好，避免错误关闭空间音频。
- 首次开启自动恢复后，各状态首次确认时补全初始偏好，避免永远只诊断不恢复。
- 自动恢复仅针对兼容索尼输出重连或返回 App，不做后台 watchdog，不与系统持续抢状态。
- Shizuku 未运行时清除旧 pendingAction，重新启动后不再阻塞自动检测。

## 本地验证

- `:app:assembleDebug`：通过。
- `:app:testDebugUnitTest`：5 个测试类共 37 个测试，0 failure，0 error。
  - WF/WH-1000X 系列匹配与拒绝无关型号；
  - 空间音频/头部跟踪模式与蓝牙输出类型；
  - 独立开关偏好、暂停状态、多设备状态及不可用状态解析；
  - 真实格式的蓝牙编码、混音格式、输出句柄与效果器解析；
  - 空间线程路由、零输出流与效果记录边界；
  - 三步方向诊断的 20 个场景与异常输入。
- `:app:lintDebug`：通过，0 error。
- APK 权限：仅 `BLUETOOTH_CONNECT` 和 Shizuku `API_V23`；无 `INTERNET`。
- 无 `su`、无 hidraw。只读 dump 有 4 MiB 上限和 8 秒整体超时，错误不携带原始 dump，报告不输出原始 MAC 地址。
- 当前 App 端与服务端接受 Shizuku UID 2000（ADB shell）和 UID 0（Root）；姿态监听注册后清理，音频设备与 Spatializer 观察者在销毁时注销。

## 真机与延迟边界

早期版本已在小米 15 / HyperOS 4 / Android 17 与 WF-1000XM5 固件 6.1.0 上验证空间音频和 RELATIVE_WORLD；v0.2.0 的独立开关由用户确认有效。

v0.3.x 未安装到手机。v0.4.0 已安装到手机；通用匹配、状态刷新、自动恢复和方向诊断仍建议按具体耳机与 ROM 做进一步真机验证。v0.4.4 已由用户安装并实听确认声源方向修复。

延迟指标严格区分姿态回调间隔、处理耗时、AudioPolicy 缓冲、AudioFlinger 写延迟及无法直接测量的端到端跟踪延迟。

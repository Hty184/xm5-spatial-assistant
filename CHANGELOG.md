# 更新日志

> **安装要求：** 安装 v0.4.4 前必须先卸载手机上已安装的旧版 App，再安装新版 APK；卸载会清除本地偏好设置，建议先复制诊断报告。

## v0.4.4 — 2026-12-14（世界相对模式校正修复）

- 根据用户提供的真机报告发现：设备只支持头部跟踪模式 `[1]`（`RELATIVE_WORLD`），而 v0.4.3 仅在模式 2 时应用 180°校正，模式 1 实际请求的是零变换，因此开关看起来没有效果。
- 现在 `RELATIVE_WORLD` 与 `RELATIVE_DEVICE` 两种标准相对模式都会按开关状态请求 180° Z 轴旋转；关闭跟踪或关闭校正时请求恢复零变换。重新居中后也会重新应用当前校正选择。
- 报告现在明确显示相对环境/世界参考和校正请求结果。`setGlobalTransform()` 没有回读接口，用户已在同一手机、耳机和音源上实听确认声源方向恢复正常。
- Shizuku 用户服务版本/tag 更新，避免旧服务进程继续处理新请求；保留原包名和历史 debug 签名。本次发布仍要求先卸载旧版 App 后全新安装。
- `:app:assembleDebug` 构建通过；APK `XM5-Spatial-Assistant-v0.4.4-debug.apk` 为 883,035 字节，SHA-256 `DAD6F858A4637E0EF1DBEF4A2952DE8E2697F59E615E83220FBF389306E9637A`；包名 `com.xm5.spatial`，versionCode 9，versionName 0.4.4。
- APK 签名证书 SHA-256 为 `547B7B1CF9E843993192EA31F8E3F61B7637251FD95566CCF75F4E5987C304F8`，与 v0.4.0/v0.4.2 相同；从签名机制上可以覆盖这些版本，但本次发布要求先卸载旧版后全新安装。已生成完整源码包 `xm5-spatial-assistant-v0.4.4-source.zip`，未包含签名私钥或本机配置。
- 用户已在真机复测，确认声源方向恢复正常；本次不运行单元测试或 lint。

## v0.4.3 — 2026-12-14（方向校正验证版）

- 在 `RELATIVE_DEVICE` 模式下增加可开关的手机前方声场校正：通过 Android `Spatializer.setGlobalTransform()` 设置 180° Z 轴旋转，补偿手机屏幕法线与听者朝向相反时的前后方向。
- 开启头部跟踪时默认应用校正；关闭头部跟踪时请求恢复零变换。重新居中时再次应用当前选择。
- 新增“手机前方声场校正（180°）”开关，方便在真机上直接比较修正前后；模式回退到 `RELATIVE_WORLD` 时不应用该校正。
- 报告明确标示变换请求结果；Android 公开接口不提供该全局变换的回读，因此仍需真机听感确认。
- 继承 v0.4.2 的 Root/ADB Shizuku、相对设备模式、方向诊断和原有签名配置。
- `:app:assembleDebug` 构建通过；APK 为 933,992 字节，SHA-256 `ACC53C26CB8A54D2D49B782EC390997BF2FF695E0B7C67196E8B33F7C95D1F86`，debug 证书与 v0.4.0 相同。
- 本次未运行单元测试或 lint；手机复测待完成。

## v0.4.2 — 2026-12-14

> v0.4.2 使用与 v0.4.0 相同的 debug 证书，可直接覆盖更新 v0.4.0。v0.4.1 使用了不同证书，需先卸载该版本。

### 变更

- 头部跟踪优先选择相对设备/屏幕模式 `RELATIVE_DEVICE`（数值 2），设备不支持时回退到相对环境模式 `RELATIVE_WORLD`（数值 1）。
- 控制结果与诊断报告同时显示“期望/请求的跟踪模式”和“系统回读模式”，便于确认 ROM 是否真正接受请求。
- 三步方向诊断改为引导用户将手机屏幕朝向自己并固定在正前方，再重新居中；这与屏幕相对模式的参考方向一致。
- 功能及安全边界保持不变：不调用 `su`、不读取 `/dev/hidraw`、不申请网络权限、不包含广告或遥测。

### 发布文件

| 文件 | 说明 |
| --- | --- |
| `XM5-Spatial-Assistant-v0.4.2-debug.apk` | 安装包，881,943 字节；包名 `com.xm5.spatial`，versionCode 7，versionName 0.4.2 |
| `xm5-spatial-assistant-v0.4.2-source.zip` | 与 tag `v0.4.2` 对应的完整源码包 |

- APK SHA-256：`9FCF71E9059B93C3B2014E3050D27C58C4F77AFA619C9543E81E75A6B254C3B8`
- debug 证书 SHA-256：`547B7B1CF9E843993192EA31F8E3F61B7637251FD95566CCF75F4E5987C304F8`（与 v0.4.0 APK 相同）
- 源码包由 tag `v0.4.2` 打包生成，内容与仓库中该 tag 的源码一致（GitHub Release 同时提供自动生成的 Source code 压缩包）。

### 构建与验证

- `:app:assembleDebug` 构建通过。
- 本次未运行单元测试或 lint。
- 真机尚未复测；需要确认具体 HyperOS/耳机组合是否接受屏幕相对模式，以及声场是否回到手机前方。
- 详细记录见 [VERIFICATION.md](VERIFICATION.md)。

## v0.4.1 — 2026-12-14

此版本未单独发布 GitHub Release，其改动包含在 v0.4.2 中。

- Shizuku 用户服务支持 ADB shell（UID 2000）与 Root（UID 0）两种启动身份；其他 UID 会被拒绝执行。
- 引入 `ShizukuIdentity`，统一判断和展示当前受支持的 Shizuku 身份。
- 用户服务进程名调整为 `xm5_audio`，服务版本 7，系统服务 tag 为 `xm5_audio_v3`。
- debug 构建支持读取项目本地 `.android/debug.keystore` 以复用历史签名；该目录保持 Git 忽略，私钥不提交。
- 仍不直接调用 `su`；Root 能力仅通过 Shizuku 启动用户服务时获得。

## v0.4.0 — 2026-11-23

- 支持 WF-1000X/M 与 WH-1000X/M 系列名称匹配，包括原始 1000X 和各 M 后缀型号；设备必须同时通过名称匹配和 `hasHeadTracker()`，老型号可安装和诊断，但不伪造头部跟踪能力。
- 多个索尼目标并存时拒绝任选设备，避免误操作；报告按设备块解析，多个目标不合并状态。
- 基础界面兼容 Android 8.0+（API 26）；Spatializer 与 Shizuku 系统控制仅在受支持版本加载，旧版本返回明确提示。
- 去除 XM5 与 HyperOS 专属提示；无法读取的 dump 字段显示未知，不输出原始错误内容。
- 修复开关状态：开关只表示所选设备的偏好，不再被暂停播放、路由变化或暂时 DISABLED 强制改成关闭；当前输出可用性、当前跟踪模式和设备偏好分开显示。
- 新增可选“自动恢复”并默认关闭：仅在用户启用后，于输出重连或返回 App 时重试偏好；不做后台轮询，不持续抢占状态。
- 新增音频诊断：蓝牙编码、编码采样率/位深/声道、当前输出设备与 A2DP 播放状态；分别显示蓝牙编码与 Spatializer/AudioFlinger 混音格式。
- 新增输出链路与效果器分析：核对 `getOutput()`、`mSpatOutput`、`spatial_out` 与 SPATIALIZER 线程；区分联合处理与可能重复空间化。
- 新增真实 Spatializer 姿态回调测量与三步头部方向诊断（正前方校准、左转、右转）。
- 只读诊断可通过 Shizuku 用户服务直接执行 `dumpsys`，不启动 shell、不调用 `su` 或 hidraw；报告不包含原始蓝牙 MAC 地址。
- 本地验证：`:app:assembleDebug` 通过；`:app:testDebugUnitTest` 共 37 个测试、0 failure/0 error；`:app:lintDebug` 通过、0 error；APK 权限仅 `BLUETOOTH_CONNECT` 与 Shizuku `API_V23`。
- 发布 APK：`XM5-Spatial-Assistant-v0.4.0-debug.apk`，930,355 字节，SHA-256 `F045F5A7790F26B8D0B3085D6D95C045824A90FDB86BCDC60D7D2A24104EB6F3`；已安装到手机。

## v0.3.1 — 日期未记录

- 新增三步头部方向诊断（正前方校准、左转、右转），同时分析姿态变化与用户听感，区分姿态不清、方向正常、系统补偿疑似反向及数据不足。
- 不直接交换声道，方向诊断仅作辅助判断。

## v0.3.0 — 日期未记录

- 新增蓝牙编码格式、编码采样率/位深/声道、当前输出设备与 A2DP 播放状态诊断。
- 分别显示蓝牙编码格式和 Spatializer/AudioFlinger 混音格式，核对 `getOutput()`、`mSpatOutput`、`spatial_out` 与 SPATIALIZER 线程。
- 分析当前空间输出上的已启用效果器，区分联合处理与可能重复空间化，不把 Music Volume Listener 误判为第二次空间化。
- 通过真实 Spatializer 姿态回调测量更新率、平均/最大回调间隔和处理耗时；没有传感器时间戳时明确标记端到端延迟不可直接测量。

## v0.2.0 — 2026-11-22

- 新增独立的“空间音频”和“头部跟踪”开关，分别控制 `Spatializer.setEnabled()` 与头部跟踪设备设置，并在操作后回读状态。
- 用户已在小米 15 上手动确认两个独立开关有效。
- 发布 APK：`XM5-Spatial-Assistant-v0.2.0-debug.apk`。

## v0.1.0

- 首个验证版本；在小米 15 / HyperOS 4 / Android 17 与 WF-1000XM5 固件 6.1.0 上确认：Spatializer 为 MULTICHANNEL、A2DP 已关联头 tracker、跟踪模式可进入 RELATIVE_WORLD。
- 提供普通接口检测、Shizuku 深度检测和基础系统控制能力。

---

安装、权限与结果解释请以 [README.md](README.md) 为准；构建和测试记录见 [VERIFICATION.md](VERIFICATION.md)。

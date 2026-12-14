# Sony 空间音频助手（Shizuku 实验版）

最新版本：v0.4.4（versionCode 9，修复“声源定位在头后”问题，已由用户真机实听确认）。项目地址：<https://github.com/Hty184/xm5-spatial-assistant>。

- APK 下载：[GitHub Release v0.4.4](https://github.com/Hty184/xm5-spatial-assistant/releases/tag/v0.4.4) 中的 `XM5-Spatial-Assistant-v0.4.4-debug.apk`
- 源码下载：同一 Release 中的 `xm5-spatial-assistant-v0.4.4-source.zip`，或直接查看 [main 分支](https://github.com/Hty184/xm5-spatial-assistant)
- APK SHA-256：`DAD6F858A4637E0EF1DBEF4A2952DE8E2697F59E615E83220FBF389306E9637A`
- 包名：`com.xm5.spatial`；APK 大小：883,035 字节；使用 Android Debug 证书签名，仅供个人测试。

> [!IMPORTANT]
> **安装前请先卸载旧版：** 安装 v0.4.4 前，请先卸载手机上已安装的旧版 App，再安装新版 APK。卸载会清除本地偏好设置，建议先在旧版中“复制报告”保存诊断结果。
> v0.4.4 与 v0.4.0/v0.4.2/v0.4.3 使用同一 debug 证书，v0.4.1 使用不同证书；虽然部分旧版本从签名机制上可以覆盖安装，本版发布仍要求先卸载旧版后全新安装。Android 若提示签名不一致，说明已安装版本使用了不同证书。

面向 Sony WF-1000X/M 与 WH-1000X/M 系列的 Android 能力诊断与系统控制工具。支持不同品牌 ROM；基础界面兼容 Android 8.0+，Spatializer 系统控制要求 Android 13+，实际功能仍取决于手机和耳机能力。

## 重要边界

这不是“破解索尼协议”的工具，也不能保证在每一台手机上开启功能。

- 本 App 不直接调用 `su`，不读取 `/dev/hidraw`；Shizuku 用户服务支持 ADB shell（UID 2000）与 Root（UID 0）两种启动身份。
- 普通 App 模式只读取 Android 公开的 Spatializer、音频输出和传感器状态。
- 可选 Shizuku 模式运行用户服务；Shizuku 授权后可使用 ADB shell 或 Root 身份，调用 Android 已有的空间音频与头部跟踪系统接口。Root 模式下，这些系统操作会以 Root 权限执行。
- 如果 ROM 没有空间音频引擎、没有为索尼耳机关联头 tracker，App 不能凭空补齐驱动。老款 WF/WH 型号可以安装和检测，但不保证具有空间音频或头部跟踪能力。
- 当前版本不处理其他播放器的声音，也不是 Sony 360 Reality Audio 或 Dolby Atmos。
- 只有在普通接口确实公开 `TYPE_HEAD_TRACKER` 时，后续无 Root 独立空间播放器才有实现基础。

## 功能

1. 普通接口检测：Spatializer 支持等级、开关、当前输出可用性、头部跟踪可用性。
2. 检查第三方 App 是否能看到 `TYPE_HEAD_TRACKER`（数值类型 37）。
3. 列出当前音频输出，不记录或复制蓝牙 MAC 地址。
4. Shizuku 深度检测：逐个输出调用 `hasHeadTracker()`，检查设备关联和启用状态。
5. **独立空间音频开关**：分别开启或关闭 `Spatializer.setEnabled()`，短暂重试并回读实际状态。
6. **独立头部跟踪开关**：分别开启或关闭兼容索尼头 tracker 与跟踪模式；操作后自动进行深度检测并同步开关。
7. 开关位置由设备设置和跟踪模式决定，暂停播放或路由变化导致的“当前输出不可用”单独显示，不再误显示为关闭；返回前台自动做只读状态复核。
8. 可选“自动恢复”：仅在用户启用后，于输出重连或返回 App 时重试之前的偏好，不做后台循环，也不阻止系统随播放暂停而暂时停用。
9. 调用系统“重新居中”接口。
10. 一键复制诊断报告；无网络权限、无账号、无广告、无遥测。
11. v0.3.0 新增蓝牙编码、编码采样率/位深/声道、当前输出设备与 A2DP 播放状态诊断。
12. 分别显示蓝牙编码格式和 Spatializer/AudioFlinger 混音格式，核对 `getOutput()`、`mSpatOutput`、`spatial_out` 与 SPATIALIZER 线程。
13. 分析当前空间输出上的已启用效果器，区分联合处理与可能重复空间化，不把 Music Volume Listener 误判为第二次空间化。
14. 通过真实 Spatializer 姿态回调测量更新率、平均/最大回调间隔和处理耗时；没有传感器时间戳时明确标记端到端延迟不可直接测量。
15. 只读诊断通过 Shizuku 用户服务直接执行 `dumpsys`，不启动 shell、不调用 `su` 或 hidraw；报告不包含原始蓝牙 MAC 地址。
16. v0.3.1 新增三步头部方向诊断：正前方校准、左转、右转；同时分析姿态变化与用户听感，区分姿态不清、方向正常、系统补偿疑似反向及数据不足，不直接交换声道。
17. v0.4.1 支持 Shizuku 以 ADB shell（UID 2000）或 Root（UID 0）身份运行用户服务；其他 UID 会被拒绝执行。
18. v0.4.2 优先使用相对设备/屏幕的头部跟踪模式，使静止手机前方的声场以手机方向为参照；设备不支持时回退到相对环境模式。结果报告会同时显示请求模式与系统回读模式。
19. v0.4.3 工作树增加可开关的手机前方声场校正（180° Z 轴旋转）。
20. v0.4.4 修正校正条件：`RELATIVE_WORLD`（模式 1）和 `RELATIVE_DEVICE`（模式 2）都会应用校正；若手机仅支持 `[1]`，原 v0.4.3 会退回零变换。用户已在真机上安装本版并实听确认“声源定位在头后”问题已解决。

## 下载与安装

### 获取文件

- APK：在 [v0.4.4 Release](https://github.com/Hty184/xm5-spatial-assistant/releases/tag/v0.4.4) 下载 `XM5-Spatial-Assistant-v0.4.4-debug.apk`。
- 源码：下载同一 Release 中的 `xm5-spatial-assistant-v0.4.4-source.zip`，或执行 `git clone https://github.com/Hty184/xm5-spatial-assistant.git`（main 分支）。
- 校验（可选）：

  ```powershell
  Get-FileHash .\XM5-Spatial-Assistant-v0.4.4-debug.apk -Algorithm SHA256
  ```

  结果应为 `DAD6F858A4637E0EF1DBEF4A2952DE8E2697F59E615E83220FBF389306E9637A`。

### 安装步骤

1. **先在手机上卸载任何已安装的旧版 Sony 空间音频助手**，再继续下一步。不要直接覆盖安装。
2. 卸载会清除本机偏好设置；如需保留诊断结果，请先在旧版 App 中点击“复制报告”保存。卸载后重新安装，并重新授予“附近设备”权限和 Shizuku 授权。
3. 将 `XM5-Spatial-Assistant-v0.4.4-debug.apk` 传到手机，允许系统“安装未知应用”后安装。
4. 安装完成后，按提示授予“附近设备”权限；如需系统控制功能，再按提示授予 Shizuku 权限。
5. 如使用 Shizuku，请确认 Shizuku 仍在运行；手机重启后通常需要按 Shizuku 指引重新启动。

### 准备 Shizuku（可选，用于系统控制）

1. 在 Android 蓝牙设置中连接兼容的 WF/WH-1000X 系列耳机。调试时优先使用经典蓝牙/A2DP；若 LDAC 下不稳定，可暂时改用 AAC。
2. 从 Shizuku 官方页面安装 Shizuku 13+：<https://shizuku.rikka.app/download/>。
3. 在开发者选项中启用无线调试，按 Shizuku 指引配对并启动；有 Root 的设备也可按 Shizuku 指引以 Root 模式启动。设备重启后通常需要重新启动 Shizuku。
4. 基础界面兼容 Android 8.0+；Spatializer 系统控制需要 Android 13+；Shizuku 用户服务仅接受 ADB shell（UID 2000）或 Root（UID 0）身份。

### 推荐操作顺序

1. 打开 App，允许“附近设备”权限，查看普通接口报告。
2. 点“仅做 Shizuku 深度检测”，授予 Shizuku 权限。
3. 查看每个输出是否有“已关联头 tracker: 是”。
4. 只有存在候选项时，打开“头部跟踪”开关才有实际意义；“空间音频”开关可独立控制。
5. 两个开关都可以分别开启和关闭。检查返回的 `OUTCOME` 和回读状态，不要只凭开关位置判断成功。
6. 将手机屏幕朝向你并固定在前方；开启头部跟踪后，在 `RELATIVE_WORLD` 或 `RELATIVE_DEVICE` 下默认会请求“手机前方声场校正（180°）”。点“重新居中”后再检查声场。如果原来方向正确，可关闭校正开关做对照。报告应显示“已请求 180°绕 Z 轴旋转”；接口不提供变换回读，最终仍以实听为准。
7. 点“复制报告”保留结果，用于进一步适配 HyperOS。

### 结果解释

- 空间音频 `OUTCOME=VERIFIED`：请求后的系统回读与目标一致。只代表接口状态，不代表所有音乐/App 都支持空间音频。
- 头部跟踪 `OUTCOME=DEVICE_SETTING_VERIFIED`：所选 WF-1000XM5 的设备设置与当前全局状态已回读，但仍需实际播放确认音频路由，不能视为所有场景完全生效。
- 深度检测 `OUTCOME=NO_ASSOCIATED_TRACKER`：所有输出查询成功，Android 音频系统没有关联头 tracker。当前 ROM 下无法通过这条无 Root 路线强制开启。
- `OUTCOME=XM5_NOT_FOUND`：未找到名称明确匹配 WF-1000XM5 的目标，App 不会退而操作 WH 耳机或其他输出。
- `OUTCOME=INCONCLUSIVE`：部分或全部查询失败，不能把失败误判成“不支持”。
- `OUTCOME=NOT_APPLIED`：调用后状态未改变，可能是 HyperOS 权限限制、接口变化或设备不兼容。
- `OUTCOME=UNSUPPORTED_IDENTITY`：Shizuku UID 不是 ADB shell（2000）或 Root（0），App 已拒绝执行。
- `SecurityException`：当前 Shizuku 身份也被 ROM 拒绝，不能通过重复点击绕过。
- 普通接口“头部传感器: 是”：可继续开发只处理本 App 音频的无 Root 独立播放器。
- Spatializer 支持等级 `NONE`：系统未声明空间音频能力，本 App 无法安装该能力。

## 版本更新与验证

- 变更历史：[CHANGELOG.md](CHANGELOG.md)
- 构建、签名与测试记录：[VERIFICATION.md](VERIFICATION.md)

v0.4.4 主要变化：

- 修复“声源定位在头后”：`RELATIVE_WORLD`（模式 1）和 `RELATIVE_DEVICE`（模式 2）现在都会按校正开关请求 180° Z 轴旋转；关闭头部跟踪或关闭校正时恢复零变换。
- 重新居中后会重新应用当前校正选择；默认开启“手机前方声场校正（180°）”，可手动关闭进行对比。
- 报告明确显示请求的跟踪模式、系统回读模式和校正请求结果；`setGlobalTransform()` 没有回读接口，本次结果已由用户在同一手机、耳机和音源上实听确认。
- Shizuku 用户服务版本更新到 9、系统服务 tag 更新到 `xm5_audio_v5`；仍支持 ADB shell（UID 2000）与 Root（UID 0）身份。
- 发布包：`XM5-Spatial-Assistant-v0.4.4-debug.apk`（883,035 字节，SHA-256 `DAD6F858A4637E0EF1DBEF4A2952DE8E2697F59E615E83220FBF389306E9637A`）与 `xm5-spatial-assistant-v0.4.4-source.zip`。

## 技术结构

```text
MainActivity
  ├─ PublicDiagnostics（普通 App、公开 SDK）
  └─ Shizuku AIDL
       └─ Xm5ShizukuService（UID 2000 ADB shell 或 UID 0 Root）
            └─ ShellAudioController
                 ├─ diagnose / hasHeadTracker
                 ├─ setEnabled + 状态回读
                 ├─ setHeadTrackerEnabled + 状态回读
                 └─ recenterHeadTracker
```

Shizuku 官方文档说明，用户服务进程不受 non-SDK 接口限制。因此隐藏系统接口的反射只放在 Shizuku 用户服务中，不在普通 App 进程中规避 Android 限制。

参考：

- Sony 官方说明：<https://helpguide.sony.net/mdr/hpc/v1/zh-cn/contents/TP1001276411.html>
- Shizuku API：<https://github.com/RikkaApps/Shizuku-API>
- AOSP Spatializer：<https://github.com/aosp-mirror/platform_frameworks_base/blob/android13-release/media/java/android/media/Spatializer.java>
- AOSP Sensor：<https://github.com/aosp-mirror/platform_frameworks_base/blob/android13-release/core/java/android/hardware/Sensor.java>

## 构建

需要 JDK 17、Android SDK 36、Gradle 8.14。先复制 `local.properties.example` 为 `local.properties`，并改成自己的 SDK 路径。

构建脚本会在存在 `.android/debug.keystore` 时复用它进行 debug 签名；该项目录已加入 Git 忽略规则，私钥不会上传。若本地没有该密钥，Gradle 会回退到 Android 默认 debug 签名。发布 APK 使用历史 debug 证书签名（证书 SHA-256：`547B7B1CF9E843993192EA31F8E3F61B7637251FD95566CCF75F4E5987C304F8`，与 v0.4.0 相同）。

> **安装要求：** 安装 v0.4.4 前必须先卸载手机上已安装的旧版 App，再安装新版 APK；详见上文“下载与安装”。不要依赖覆盖安装升级。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`。

v0.1.0 已在小米 15 / HyperOS 4 / Android 17 与 WF-1000XM5 固件 6.1.0 上确认：Spatializer 为 MULTICHANNEL、A2DP 已关联头 tracker、跟踪模式可进入 RELATIVE_WORLD。v0.2.0 已安装到同一设备，用户已手动确认两个独立开关按钮有效。v0.4.4 已由用户安装到目标设备并实听确认声源方向问题已解决。

## 许可证

项目代码采用 MIT License。Shizuku API 同样采用 MIT License，详见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)。

package com.xm5.spatial;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.Spatializer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.IBinder;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

@SuppressLint("SetTextI18n") // This experimental build intentionally ships Chinese-only diagnostics.
public final class MainActivity extends Activity {
    private static final int REQUEST_BLUETOOTH = 4104;
    private static final int REQUEST_SHIZUKU = 4105;
    private static final int SHIZUKU_SERVICE_VERSION = 9;
    private static final int INK = Color.rgb(23, 32, 51);
    private static final int MUTED = Color.rgb(102, 112, 133);
    private static final int ACCENT = Color.rgb(70, 87, 217);
    private static final int TEAL = Color.rgb(19, 124, 113);

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private TextView summary;
    private TextView publicReport;
    private TextView shizukuStatus;
    private TextView shizukuReport;
    private Switch spatialSwitch;
    private Switch headTrackingSwitch;
    private Switch frontCorrectionSwitch;
    private Switch autoRestoreSwitch;
    private SharedPreferences preferences;
    private AudioManager audioManager;
    private Object spatialStateObserver;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AudioDeviceCallback audioDeviceCallback = new AudioDeviceCallback() {
                @Override
                public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
                    refreshPublicDiagnostics();
                    for (AudioDeviceInfo device : addedDevices) {
                        if (SonyDeviceMatcher.isSony1000XSeries(
                                String.valueOf(device.getProductName()))) {
                            mainHandler.postDelayed(() -> maybeAutoDiagnose(), 800);
                            break;
                        }
                    }
                }

                @Override
                public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
                    refreshPublicDiagnostics();
                }
            };
    private Button shellDiagnoseButton;
    private Button recenterButton;
    private Button diagnosticsButton;
    private Button poseButton;
    private Button directionButton;
    private TextView diagnosticsReport;
    private int directionStage;
    private DirectionCheckAnalyzer.PoseSummary directionBaseline;
    private DirectionCheckAnalyzer.PoseSummary directionLeft;
    private DirectionCheckAnalyzer.PoseSummary directionRight;
    private int directionAudioLeft = DirectionCheckAnalyzer.AUDIO_UNKNOWN;
    private int directionAudioRight = DirectionCheckAnalyzer.AUDIO_UNKNOWN;
    private String latestPublicReport = "";
    private String latestShellReport = "";
    private String latestDiagnosticsReport = "";
    private String pendingAction;
    private IXm5ShizukuService service;
    private boolean serviceBound;
    private boolean bindRequested;
    private boolean destroyed;
    private boolean shellBusy;
    private boolean suppressSwitchChanges;
    private boolean lastSpatialEnabled;
    private boolean spatialStateKnown;
    private boolean lastHeadTrackingEnabled;
    private boolean headTrackingStateKnown;
    private boolean headTrackingAvailabilityKnown;
    private boolean lastHeadTrackingAvailable;

    private final Shizuku.UserServiceArgs serviceArgs = new Shizuku.UserServiceArgs(
            new ComponentName(BuildConfig.APPLICATION_ID, Xm5ShizukuService.class.getName()))
            .processNameSuffix("xm5_audio")
            .debuggable(BuildConfig.DEBUG)
            .version(SHIZUKU_SERVICE_VERSION)
            .tag("xm5_audio_v5");

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            bindRequested = false;
            if (destroyed) {
                try {
                    Shizuku.unbindUserService(serviceArgs, serviceConnection, true);
                } catch (Throwable ignored) {
                }
                return;
            }
            serviceBound = true;
            service = IXm5ShizukuService.Stub.asInterface(binder);
            updateShizukuStatus();
            if (pendingAction != null) executeShell(pendingAction);
            else setShellBusy(false);
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            bindRequested = false;
            serviceBound = false;
            service = null;
            if (!destroyed) {
                pendingAction = null;
                setShellBusy(false);
                updateShizukuStatus();
            }
        }

        @Override
        public void onBindingDied(ComponentName name) {
            bindRequested = false;
            serviceBound = false;
            service = null;
            if (!destroyed) {
                pendingAction = null;
                setShellBusy(false);
                showShellResult("OUTCOME=BINDING_DIED\nShizuku 服务绑定失效，请重试。");
                updateShizukuStatus();
            }
        }
    };

    private final Shizuku.OnBinderReceivedListener binderReceivedListener = this::updateShizukuStatus;
    private final Shizuku.OnBinderDeadListener binderDeadListener = () -> runOnUiThread(() -> {
        if (destroyed) return;
        service = null;
        serviceBound = false;
        bindRequested = false;
        pendingAction = null;
        setShellBusy(false);
        updateShizukuStatus();
    });
    private final Shizuku.OnRequestPermissionResultListener permissionListener = (requestCode, grantResult) -> {
        if (requestCode != REQUEST_SHIZUKU || destroyed) return;
        updateShizukuStatus();
        if (grantResult == PackageManager.PERMISSION_GRANTED && pendingAction != null) {
            bindAndRun(pendingAction);
        } else if (grantResult != PackageManager.PERMISSION_GRANTED) {
            pendingAction = null;
            showShellResult("OUTCOME=PERMISSION_DENIED\n未获得 Shizuku 授权，未执行系统操作。");
            syncSwitchStates();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        preferences = getSharedPreferences("audio_preferences", MODE_PRIVATE);
        buildUi();
        audioManager = getSystemService(AudioManager.class);
        if (audioManager != null) {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler);
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    spatialStateObserver = new SpatialStateObserver(audioManager, mainHandler::post,
                            this::refreshPublicDiagnostics);
                } catch (Throwable ignored) {
                    spatialStateObserver = null;
                }
            }
        }
        Shizuku.addBinderReceivedListener(binderReceivedListener);
        Shizuku.addBinderDeadListener(binderDeadListener);
        Shizuku.addRequestPermissionResultListener(permissionListener);
        if (Build.VERSION.SDK_INT >= 31
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, REQUEST_BLUETOOTH);
        }
        refreshPublicDiagnostics();
        updateShizukuStatus();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(32));
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));

        TextView title = text("Sony 空间音频助手", 28, INK, true);
        root.addView(title);
        TextView subtitle = text("WF/WH-1000X 系列 · Android 8+ · 可选 Shizuku", 14, MUTED, false);
        subtitle.setPadding(0, dp(6), 0, dp(18));
        root.addView(subtitle);

        summary = text("正在检测…", 17, ACCENT, true);
        summary.setPadding(dp(18), dp(18), dp(18), dp(18));
        summary.setBackground(rounded(Color.rgb(233, 236, 255), 18));
        root.addView(summary, margins(-1, -2, 0, 0, 0, 14));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button refresh = button("重新检测", false);
        refresh.setOnClickListener(v -> refreshPublicDiagnostics());
        actions.addView(refresh, new LinearLayout.LayoutParams(0, dp(52), 1));
        Button copy = button("复制报告", false);
        copy.setOnClickListener(v -> copyReport());
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(0, dp(52), 1);
        copyParams.leftMargin = dp(10);
        actions.addView(copy, copyParams);
        root.addView(actions, margins(-1, -2, 0, 0, 0, 14));

        LinearLayout publicCard = card();
        publicCard.addView(text("01  普通接口检测", 18, INK, true));
        publicCard.addView(text("只读取公开状态，不修改系统。", 13, MUTED, false), margins(-1, -2, 0, 5, 0, 10));
        publicReport = text("", 12, INK, false);
        publicReport.setTypeface(Typeface.MONOSPACE);
        publicReport.setTextIsSelectable(true);
        publicReport.setLineSpacing(0, 1.25f);
        publicCard.addView(publicReport);
        root.addView(publicCard, margins(-1, -2, 0, 0, 0, 14));

        LinearLayout shellCard = card();
        shellCard.addView(text("02  Shizuku 系统控制", 18, INK, true));
        shellCard.addView(text("支持 ADB shell 或 Root 模式；先检测、再设置、最后回读验证。", 13, MUTED, false),
                margins(-1, -2, 0, 5, 0, 8));
        shizukuStatus = text("正在检查 Shizuku…", 14, TEAL, true);
        shellCard.addView(shizukuStatus, margins(-1, -2, 0, 0, 0, 10));

        addIndependentSwitches(shellCard);
        shellDiagnoseButton = button("仅做 Shizuku 深度检测", false);
        shellDiagnoseButton.setOnClickListener(v -> ensureShizukuThen("diagnose"));
        shellCard.addView(shellDiagnoseButton, margins(-1, dp(50), 0, 0, 0, 8));
        recenterButton = button("头部跟踪重新居中", false);
        recenterButton.setOnClickListener(v -> ensureShizukuThen("recenter"));
        shellCard.addView(recenterButton, margins(-1, dp(50), 0, 0, 0, 8));
        Button help = button("Shizuku 配置说明", false);
        help.setOnClickListener(v -> showShizukuHelp());
        shellCard.addView(help, margins(-1, dp(50), 0, 0, 0, 12));
        shizukuReport = text("尚未执行 Shizuku 检测。", 12, INK, false);
        shizukuReport.setTypeface(Typeface.MONOSPACE);
        shizukuReport.setTextIsSelectable(true);
        shizukuReport.setLineSpacing(0, 1.25f);
        shellCard.addView(shizukuReport);
        root.addView(shellCard, margins(-1, -2, 0, 0, 0, 14));

        LinearLayout diagnosticsCard = card();
        diagnosticsCard.addView(text("03  音频链路与姿态诊断", 18, INK, true));
        diagnosticsCard.addView(text("只读 dumpsys 与 Spatializer 回调，不修改音效参数。", 13, MUTED, false),
                margins(-1, -2, 0, 5, 0, 10));
        diagnosticsButton = button("完整诊断：编码 / 格式 / 效果器 / 输出", true);
        diagnosticsButton.setOnClickListener(v -> ensureShizukuThen("audioDiagnostics"));
        diagnosticsCard.addView(diagnosticsButton, margins(-1, dp(52), 0, 0, 0, 8));
        poseButton = button("测量 5 秒头部姿态更新率与回调间隔", false);
        poseButton.setOnClickListener(v -> ensureShizukuThen("poseMeasure"));
        diagnosticsCard.addView(poseButton, margins(-1, dp(52), 0, 0, 0, 8));
        directionButton = button("头部方向诊断：正前方 / 左转 / 右转", false);
        directionButton.setOnClickListener(v -> startDirectionCheck());
        diagnosticsCard.addView(directionButton, margins(-1, dp(52), 0, 0, 0, 12));
        diagnosticsReport = text("尚未执行音频链路诊断。测量姿态时请自然转动头部，重新居中仍使用上方按钮。", 12, INK, false);
        diagnosticsReport.setTypeface(Typeface.MONOSPACE);
        diagnosticsReport.setTextIsSelectable(true);
        diagnosticsReport.setLineSpacing(0, 1.25f);
        diagnosticsCard.addView(diagnosticsReport);
        root.addView(diagnosticsCard, margins(-1, -2, 0, 0, 0, 14));

        TextView limits = text(
                "边界说明\n"
                        + "• Shizuku 可用 ADB shell 或 Root 模式；本 App 不调用 su，也不读取 /dev/hidraw。\n"
                        + "• 只能开启 ROM 已有能力，不能补装耳机驱动。\n"
                        + "• 本版不处理其他音乐或视频 App 的音频。\n"
                        + "• 它不是 Sony 360 Reality Audio，也不等同于杜比全景声。\n"
                        + "• 建议测试时使用经典蓝牙/A2DP，并先在 Sound Connect 更新耳机固件。",
                13, MUTED, false);
        limits.setLineSpacing(0, 1.3f);
        limits.setPadding(dp(16), dp(14), dp(16), dp(14));
        limits.setBackground(rounded(Color.rgb(238, 241, 247), 16));
        root.addView(limits);
        setContentView(scroll);
    }

    private void addIndependentSwitches(LinearLayout parent) {
        spatialSwitch = new Switch(this);
        spatialSwitch.setText("空间音频");
        spatialSwitch.setTextSize(17);
        spatialSwitch.setTextColor(INK);
        spatialSwitch.setGravity(Gravity.CENTER_VERTICAL);
        spatialSwitch.setPadding(dp(14), dp(8), dp(14), dp(8));
        spatialSwitch.setMinHeight(dp(54));
        spatialSwitch.setBackground(rounded(Color.rgb(238, 240, 255), 14));
        spatialSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppressSwitchChanges) {
                preferences.edit().putBoolean("desired_spatial", isChecked)
                        .putBoolean("has_desired_spatial", true).apply();
                ensureShizukuThen(isChecked ? "spatialOn" : "spatialOff");
            }
        });
        parent.addView(spatialSwitch, margins(-1, -2, 0, 0, 0, 4));
        parent.addView(text("独立控制 Android Spatializer 空间音频偏好。", 12, MUTED, false),
                margins(-1, -2, 4, 0, 4, 10));

        headTrackingSwitch = new Switch(this);
        headTrackingSwitch.setText("头部跟踪（待深度检测）");
        headTrackingSwitch.setTextSize(17);
        headTrackingSwitch.setTextColor(INK);
        headTrackingSwitch.setGravity(Gravity.CENTER_VERTICAL);
        headTrackingSwitch.setPadding(dp(14), dp(8), dp(14), dp(8));
        headTrackingSwitch.setMinHeight(dp(54));
        headTrackingSwitch.setBackground(rounded(Color.rgb(231, 246, 242), 14));
        headTrackingSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppressSwitchChanges) {
                preferences.edit().putBoolean("desired_head", isChecked)
                        .putBoolean("has_desired_head", true).apply();
                ensureShizukuThen(isChecked ? "headOn" : "headOff");
            }
        });
        parent.addView(headTrackingSwitch, margins(-1, -2, 0, 0, 0, 4));
        parent.addView(text("独立控制兼容索尼头 tracker 与跟踪模式；实际听感需要空间音频输出。", 12, MUTED, false),
                margins(-1, -2, 4, 0, 4, 8));

        frontCorrectionSwitch = new Switch(this);
        frontCorrectionSwitch.setText("手机前方声场校正（180°）");
        frontCorrectionSwitch.setTextSize(15);
        frontCorrectionSwitch.setTextColor(INK);
        frontCorrectionSwitch.setPadding(dp(14), dp(4), dp(14), dp(4));
        frontCorrectionSwitch.setChecked(preferences.getBoolean("front_direction_correction", true));
        frontCorrectionSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSwitchChanges) return;
            preferences.edit().putBoolean("front_direction_correction", isChecked).apply();
            if (headTrackingSwitch.isChecked()) ensureShizukuThen("applyFrontCorrection");
        });
        parent.addView(frontCorrectionSwitch, margins(-1, -2, 0, 0, 0, 2));
        parent.addView(text("在 RELATIVE_WORLD / RELATIVE_DEVICE 模式开启跟踪时应用；关闭跟踪时会尝试恢复零变换。",
                12, MUTED, false), margins(-1, -2, 4, 0, 4, 8));

        autoRestoreSwitch = new Switch(this);
        autoRestoreSwitch.setText("自动恢复（可选）");
        autoRestoreSwitch.setTextSize(15);
        autoRestoreSwitch.setTextColor(INK);
        autoRestoreSwitch.setPadding(dp(14), dp(4), dp(14), dp(4));
        autoRestoreSwitch.setChecked(preferences.getBoolean("auto_restore", false));
        autoRestoreSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            preferences.edit().putBoolean("auto_restore", isChecked).apply();
            if (isChecked) {
                captureMissingDesiredStates();
                maybeAutoDiagnose();
            }
        });
        parent.addView(autoRestoreSwitch, margins(-1, -2, 0, 0, 0, 2));
        parent.addView(text("仅在输出重连或返回 App 时重试；不做后台循环。暂停播放时仍可能显示“当前输出不可用”。", 12, MUTED, false),
                margins(-1, -2, 4, 0, 4, 12));
        syncSwitchStates();
    }

    private void captureMissingDesiredStates() {
        if (!preferences.getBoolean("auto_restore", false)) return;
        if (spatialStateKnown && !preferences.getBoolean("has_desired_spatial", false)) {
            preferences.edit().putBoolean("desired_spatial", lastSpatialEnabled)
                    .putBoolean("has_desired_spatial", true).apply();
        }
        if (headTrackingStateKnown && !preferences.getBoolean("has_desired_head", false)) {
            preferences.edit().putBoolean("desired_head", lastHeadTrackingEnabled)
                    .putBoolean("has_desired_head", true).apply();
        }
    }

    private void syncSwitchStates() {
        if (spatialSwitch == null || headTrackingSwitch == null) return;
        suppressSwitchChanges = true;
        spatialSwitch.setChecked(lastSpatialEnabled);
        headTrackingSwitch.setChecked(lastHeadTrackingEnabled);
        if (!headTrackingStateKnown) {
            headTrackingSwitch.setText("头部跟踪（待深度检测）");
        } else if (lastHeadTrackingEnabled && headTrackingAvailabilityKnown && !lastHeadTrackingAvailable) {
            headTrackingSwitch.setText("头部跟踪（已开启·当前输出不可用）");
        } else {
            headTrackingSwitch.setText("头部跟踪");
        }
        suppressSwitchChanges = false;
    }

    private void updateHeadTrackingState(String report) {
        Boolean enabled = SwitchStateParser.parseHeadTrackingEnabled(report);
        if (enabled != null) {
            lastHeadTrackingEnabled = enabled;
            headTrackingStateKnown = true;
            captureMissingDesiredStates();
        }
        Boolean available = SwitchStateParser.parseHeadTrackingCurrentlyActive(report);
        if (available != null) {
            lastHeadTrackingAvailable = available;
            headTrackingAvailabilityKnown = true;
        }
        syncSwitchStates();
    }

    private void refreshPublicDiagnostics() {
        if (destroyed || io.isShutdown()) return;
        io.execute(() -> {
            PublicDiagnosticsSnapshotHolder holder = new PublicDiagnosticsSnapshotHolder();
            holder.snapshot = PublicDiagnostics.collect(getApplicationContext());
            runOnUiThread(() -> {
                if (destroyed) return;
                PublicDiagnostics.Snapshot snapshot = holder.snapshot;
                if (snapshot.spatializerStateRead) {
                    lastSpatialEnabled = snapshot.spatializerEnabled;
                    spatialStateKnown = true;
                    lastHeadTrackingAvailable = snapshot.headTrackerAvailable;
                    headTrackingAvailabilityKnown = true;
                }
                captureMissingDesiredStates();
                syncSwitchStates();
                latestPublicReport = snapshot.report;
                publicReport.setText(latestPublicReport);
                if (snapshot.headTrackerAvailable) {
                    summary.setText("系统报告：头部跟踪当前可用");
                    summary.setTextColor(TEAL);
                } else if (snapshot.spatializerEnabled && !snapshot.spatializerAvailable) {
                    summary.setText("偏好仍开启：当前输出暂不可用（暂停播放或路由变化）");
                    summary.setTextColor(ACCENT);
                } else if (headTrackingStateKnown && lastHeadTrackingEnabled && !lastHeadTrackingAvailable) {
                    summary.setText("头部跟踪偏好仍开启：当前输出暂不可用");
                    summary.setTextColor(ACCENT);
                } else if (snapshot.publicHeadSensorVisible) {
                    summary.setText("检测到公开头部传感器，可继续开发独立播放器");
                    summary.setTextColor(TEAL);
                } else if (snapshot.immersiveLevel == 0) {
                    summary.setText("普通接口：系统未声明空间音频能力，继续 Shizuku 复核");
                    summary.setTextColor(ACCENT);
                } else {
                    summary.setText("普通接口：尚未确认索尼头部跟踪，继续 Shizuku 复核");
                    summary.setTextColor(ACCENT);
                }
            });
        });
    }

    private void ensureShizukuThen(String action) {
        if (destroyed) return;
        pendingAction = action;
        try {
            if (!Shizuku.pingBinder()) {
                pendingAction = null;
                syncSwitchStates();
                showShizukuHelp();
                return;
            }
            int shizukuUid = Shizuku.getUid();
            if (!ShizukuIdentity.isSupported(shizukuUid)) {
                pendingAction = null;
                showShellResult("OUTCOME=UNSUPPORTED_IDENTITY\n"
                        + "Shizuku 当前身份为 " + ShizukuIdentity.label(shizukuUid) + "。\n"
                        + "本 App 仅支持 Shizuku 的 ADB shell（UID 2000）或 Root（UID 0）模式。");
                syncSwitchStates();
                return;
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(REQUEST_SHIZUKU);
                return;
            }
            bindAndRun(action);
        } catch (Throwable error) {
            pendingAction = null;
            setShellBusy(false);
            showShellResult("Shizuku 调用失败: " + PublicDiagnostics.shortError(error));
            syncSwitchStates();
        }
    }

    private void bindAndRun(String action) {
        if (destroyed) return;
        pendingAction = action;
        if (service != null) {
            executeShell(action);
            return;
        }
        if (bindRequested) {
            shizukuStatus.setText("Shizuku 音频服务正在连接，请稍候…");
            return;
        }
        setShellBusy(true);
        bindRequested = true;
        shizukuStatus.setText("Shizuku 已授权，正在启动音频服务…");
        try {
            Shizuku.bindUserService(serviceArgs, serviceConnection);
        } catch (Throwable error) {
            bindRequested = false;
            pendingAction = null;
            setShellBusy(false);
            showShellResult("绑定 Shizuku 服务失败: " + PublicDiagnostics.shortError(error));
            syncSwitchStates();
        }
    }

    private void startDirectionCheck() {
        directionBaseline = null;
        directionLeft = null;
        directionRight = null;
        directionAudioLeft = DirectionCheckAnalyzer.AUDIO_UNKNOWN;
        directionAudioRight = DirectionCheckAnalyzer.AUDIO_UNKNOWN;
        showDirectionInstruction(1);
    }

    private void showDirectionInstruction(int stage) {
        directionStage = stage;
        String title;
        String message;
        String action;
        if (stage == 1) {
            title = "第 1 步：正前方校准";
            message = "手机屏幕朝向你并固定在正前方。开启头部跟踪后先点上方“重新居中”，然后保持头部不动，测量 3 秒。";
            action = "directionBaseline";
        } else if (stage == 2) {
            title = "第 2 步：向左转头";
            message = "保持手机不动，缓慢向左转头约 45°并保持，注意哪只耳朵更响。点击开始测量 3 秒，结束后选择听感。";
            action = "directionLeft";
        } else {
            title = "第 3 步：向右转头";
            message = "保持手机不动，缓慢向右转头约 45°并保持，注意哪只耳朵更响。点击开始测量 3 秒，结束后选择听感。";
            action = "directionRight";
        }
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("开始测量", (dialog, which) -> {
                    directionStage = stage;
                    ensureShizukuThen(action);
                })
                .setNegativeButton("取消诊断", (dialog, which) -> directionStage = 0)
                .setOnCancelListener(dialog -> directionStage = 0)
                .show();
    }

    private void handleDirectionResult(String result) {
        DirectionCheckAnalyzer.PoseSummary summary = DirectionCheckAnalyzer.parse(result);
        if (summary == null) {
            directionStage = 0;
            latestDiagnosticsReport = result;
            diagnosticsReport.setText(result);
            return;
        }
        if (directionStage == 1) {
            directionBaseline = summary;
            showDirectionInstruction(2);
        } else if (directionStage == 2) {
            directionLeft = summary;
            askDirectionAudio(2);
        } else if (directionStage == 3) {
            directionRight = summary;
            askDirectionAudio(3);
        } else {
            latestDiagnosticsReport = "诊断阶段状态异常，请重新开始。";
            diagnosticsReport.setText(latestDiagnosticsReport);
        }
    }

    private void askDirectionAudio(int stage) {
        String turn = stage == 2 ? "左转" : "右转";
        new AlertDialog.Builder(this)
                .setTitle(turn + "时的听感")
                .setMessage("在保持" + turn + "姿势时，哪只耳朵的声音更突出？")
                .setPositiveButton("左耳更响", (dialog, which) ->
                        onDirectionAudio(stage, DirectionCheckAnalyzer.AUDIO_LEFT))
                .setNeutralButton("右耳更响", (dialog, which) ->
                        onDirectionAudio(stage, DirectionCheckAnalyzer.AUDIO_RIGHT))
                .setNegativeButton("差不多", (dialog, which) ->
                        onDirectionAudio(stage, DirectionCheckAnalyzer.AUDIO_SIMILAR))
                .setOnCancelListener(dialog -> directionStage = 0)
                .show();
    }

    private void onDirectionAudio(int stage, int audio) {
        if (stage == 2) {
            directionAudioLeft = audio;
            showDirectionInstruction(3);
        } else if (stage == 3) {
            directionAudioRight = audio;
            finishDirectionCheck();
        }
    }

    private void finishDirectionCheck() {
        latestDiagnosticsReport = DirectionCheckAnalyzer.analyze(directionBaseline, directionLeft,
                directionRight, directionAudioLeft, directionAudioRight);
        diagnosticsReport.setText(latestDiagnosticsReport);
        directionStage = 0;
    }

    private void executeShell(String action) {
        if (destroyed) return;
        final IXm5ShizukuService target = service;
        if (target == null || io.isShutdown()) {
            setShellBusy(false);
            return;
        }
        pendingAction = null;
        setShellBusy(true);
        if ("audioDiagnostics".equals(action)) {
            diagnosticsReport.setText("正在读取蓝牙、音频策略、AudioFlinger 与 Spatializer 状态…");
        } else if ("poseMeasure".equals(action)) {
            diagnosticsReport.setText("正在测量 5 秒姿态回调间隔与处理耗时，请自然转动头部…");
        } else if (action.startsWith("direction")) {
            diagnosticsReport.setText("正在采集 3 秒姿态数据，请保持当前测试姿势…");
        } else {
            shizukuReport.setText("正在与 Android 音频系统通信…");
        }
        try {
            io.execute(() -> {
                String result;
                try {
                    switch (action) {
                        case "enableAll":
                            result = "—— 开启空间音频 ——\n"
                                    + target.setSpatializerEnabled(true)
                                    + "\n—— 开启头部跟踪 ——\n"
                                    + target.setHeadTrackingEnabled(true,
                                            preferences.getBoolean("front_direction_correction", true));
                            break;
                        case "spatialOn":
                            result = target.setSpatializerEnabled(true);
                            break;
                        case "spatialOff":
                            result = target.setSpatializerEnabled(false);
                            break;
                        case "headOn":
                            result = target.setHeadTrackingEnabled(true,
                                            preferences.getBoolean("front_direction_correction", true))
                                    + "\n\n—— 操作后深度检测 ——\n" + target.diagnose();
                            break;
                        case "headOff":
                            result = target.setHeadTrackingEnabled(false, false)
                                    + "\n\n—— 操作后深度检测 ——\n" + target.diagnose();
                            break;
                        case "applyFrontCorrection":
                            result = target.setHeadTrackingEnabled(true,
                                            preferences.getBoolean("front_direction_correction", true))
                                    + "\n\n—— 校正后深度检测 ——\n" + target.diagnose();
                            break;
                        case "audioDiagnostics":
                            result = target.runAudioDiagnostics();
                            break;
                        case "poseMeasure":
                            result = target.measureHeadPose(5000);
                            break;
                        case "restorePreferences":
                            StringBuilder restore = new StringBuilder("【自动恢复与状态复核】\n");
                            if (preferences.getBoolean("has_desired_spatial", false)) {
                                restore.append("—— 空间音频偏好 ——\n")
                                        .append(target.setSpatializerEnabled(
                                                preferences.getBoolean("desired_spatial", true)))
                                        .append('\n');
                            }
                            if (preferences.getBoolean("has_desired_head", false)) {
                                restore.append("—— 头部跟踪偏好 ——\n")
                                        .append(target.setHeadTrackingEnabled(
                                                preferences.getBoolean("desired_head", true),
                                                preferences.getBoolean("front_direction_correction", true)))
                                        .append('\n');
                            }
                            restore.append("—— 恢复后深度检测 ——\n").append(target.diagnose());
                            result = restore.toString();
                            break;
                        case "directionBaseline":
                        case "directionLeft":
                        case "directionRight":
                            result = target.measureDirectionPose(3000);
                            break;
                        case "diagnose":
                            result = target.diagnose();
                            break;
                        case "recenter":
                            result = target.recenterHeadTracker(
                                    preferences.getBoolean("front_direction_correction", true));
                            break;
                        default:
                            result = "未知操作: " + action;
                    }
                } catch (Throwable error) {
                    result = "OUTCOME=ERROR\n" + PublicDiagnostics.shortError(error);
                }
                String finalResult = result;
                runOnUiThread(() -> {
                    if (destroyed) return;
                    if (action.startsWith("direction")) {
                        handleDirectionResult(finalResult);
                    } else if ("audioDiagnostics".equals(action) || "poseMeasure".equals(action)) {
                        latestDiagnosticsReport = finalResult;
                        diagnosticsReport.setText(finalResult);
                    } else {
                        showShellResult(finalResult);
                        updateHeadTrackingState(finalResult);
                    }
                    setShellBusy(false);
                    refreshPublicDiagnostics();
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException error) {
            if (!destroyed) {
                setShellBusy(false);
                showShellResult("OUTCOME=ERROR\n任务执行器已关闭，请重新打开 App。");
                syncSwitchStates();
            }
        }
    }

    private void showShellResult(String result) {
        latestShellReport = result;
        shizukuReport.setText(result);
    }

    private void setShellBusy(boolean busy) {
        shellBusy = busy;
        spatialSwitch.setEnabled(!busy);
        headTrackingSwitch.setEnabled(!busy);
        frontCorrectionSwitch.setEnabled(!busy);
        autoRestoreSwitch.setEnabled(!busy);
        shellDiagnoseButton.setEnabled(!busy);
        recenterButton.setEnabled(!busy);
        diagnosticsButton.setEnabled(!busy);
        poseButton.setEnabled(!busy);
        directionButton.setEnabled(!busy);
        if (busy) shizukuStatus.setText("Shizuku 操作进行中…");
        else updateShizukuStatus();
    }

    private void updateShizukuStatus() {
        runOnUiThread(() -> {
            if (destroyed || shizukuStatus == null) return;
            try {
                if (!Shizuku.pingBinder()) {
                    shizukuStatus.setText("未连接：请启动 Shizuku（ADB 或 Root 模式均可）");
                    shizukuStatus.setTextColor(MUTED);
                } else if (!ShizukuIdentity.isSupported(Shizuku.getUid())) {
                    shizukuStatus.setText("不支持当前 Shizuku 身份：" + ShizukuIdentity.label(Shizuku.getUid()));
                    shizukuStatus.setTextColor(MUTED);
                } else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    shizukuStatus.setText("Shizuku 已运行，等待本 App 授权");
                    shizukuStatus.setTextColor(ACCENT);
                } else {
                    shizukuStatus.setText(service != null
                            ? "Shizuku 已授权 · 音频服务已连接（" + ShizukuIdentity.label(Shizuku.getUid()) + "）"
                            : "Shizuku 已授权 · " + ShizukuIdentity.label(Shizuku.getUid()) + " · 可开始检测");
                    shizukuStatus.setTextColor(TEAL);
                }
            } catch (Throwable error) {
                shizukuStatus.setText("Shizuku 状态读取失败: " + PublicDiagnostics.shortError(error));
            }
        });
    }

    private void showShizukuHelp() {
        String message = "1. 安装 Shizuku 13 或更高版本。\n\n"
                + "2. 在手机的开发者选项中开启“无线调试”（旧 Android 可用电脑 ADB），按 Shizuku 指引启动。\n\n"
                + "3. 返回本 App，允许 Shizuku 授权。手机重启后通常需要重新启动 Shizuku。\n\n"
                + "4. 连接兼容的索尼耳机后先点“仅做 Shizuku 深度检测”，确认系统是否已关联头 tracker，再尝试开启。\n\n"
                + "Shizuku 授权后支持 ADB shell（UID 2000）和 Root（UID 0）两种启动身份。Root 模式下系统操作以 Root 权限执行；本 App 不调用 su，也不读取 hidraw 设备。";
        new AlertDialog.Builder(this)
                .setTitle("Shizuku 配置")
                .setMessage(message)
                .setPositiveButton("打开 Shizuku", (dialog, which) -> openShizuku())
                .setNeutralButton("下载页面", (dialog, which) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://shizuku.rikka.app/download/")));
                    } catch (Throwable error) {
                        Toast.makeText(this, "无法打开浏览器", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void openShizuku() {
        Intent launch = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
        if (launch != null) startActivity(launch);
        else Toast.makeText(this, "尚未安装 Shizuku，请先打开下载页面", Toast.LENGTH_LONG).show();
    }

    private void copyReport() {
        String text = "Sony 空间音频助手诊断报告\n\n" + latestPublicReport
                + "\n\n" + (latestShellReport.isEmpty() ? "未执行 Shizuku 检测" : latestShellReport)
                + "\n\n" + (latestDiagnosticsReport.isEmpty() ? "未执行音频链路诊断" : latestDiagnosticsReport);
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("Sony 诊断报告", text));
        Toast.makeText(this, "诊断报告已复制（不含蓝牙 MAC 地址）", Toast.LENGTH_SHORT).show();
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(rounded(Color.WHITE, 18));
        card.setElevation(dp(2));
        return card;
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setGravity(Gravity.START);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private Button button(String value, boolean primary) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setBackgroundTintList(ColorStateList.valueOf(primary ? ACCENT : Color.rgb(234, 237, 246)));
        button.setTextColor(primary ? Color.WHITE : INK);
        return button;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    private LinearLayout.LayoutParams margins(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateShizukuStatus();
        refreshPublicDiagnostics();
        maybeAutoDiagnose();
    }

    private void maybeAutoDiagnose() {
        if (destroyed || shellBusy || pendingAction != null || directionStage != 0) return;
        try {
            if (Shizuku.pingBinder() && ShizukuIdentity.isSupported(Shizuku.getUid())
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                boolean restore = preferences.getBoolean("auto_restore", false)
                        && (preferences.getBoolean("has_desired_spatial", false)
                        || preferences.getBoolean("has_desired_head", false));
                bindAndRun(restore ? "restorePreferences" : "diagnose");
            }
        } catch (Throwable ignored) {
            // A later manual refresh remains available when automatic inspection is not possible.
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_BLUETOOTH) refreshPublicDiagnostics();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        pendingAction = null;
        boolean shouldUnbind = bindRequested || serviceBound || service != null;
        bindRequested = false;
        serviceBound = false;
        service = null;
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener);
            Shizuku.removeBinderDeadListener(binderDeadListener);
            Shizuku.removeRequestPermissionResultListener(permissionListener);
        } catch (Throwable ignored) {
        }
        if (shouldUnbind) {
            try {
                Shizuku.unbindUserService(serviceArgs, serviceConnection, true);
            } catch (Throwable ignored) {
            }
        }
        if (audioManager != null) audioManager.unregisterAudioDeviceCallback(audioDeviceCallback);
        if (Build.VERSION.SDK_INT >= 33 && spatialStateObserver != null) {
            try {
                ((SpatialStateObserver) spatialStateObserver).close();
            } catch (Throwable ignored) {
            }
        }
        io.shutdownNow();
        super.onDestroy();
    }

    private static final class PublicDiagnosticsSnapshotHolder {
        PublicDiagnostics.Snapshot snapshot;
    }
}

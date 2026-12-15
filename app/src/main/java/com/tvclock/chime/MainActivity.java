package com.tvclock.chime;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.NumberPicker;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

/**
 * 设置页：用遥控器方向键移动、确认键切换。
 */
public class MainActivity extends Activity {

    private static final int[] DURATIONS = {3, 5, 10, 15};

    /** 可自定义的报时间隔范围（分钟）。 */
    private static final int MIN_INTERVAL = 1;
    private static final int MAX_INTERVAL = 720;

    private Prefs prefs;
    private TextView statusView;
    private TextView warningView;
    private Button btnEnabled;
    private Button btnInterval;
    private Button btnSeconds;
    private Button btnOnlyOff;
    private Button btnSpeak;
    private Button btnQuietEnabled;
    private Button btnQuiet;
    private Button btnChimeVolume;
    private Button btnSpeechRate;
    private Button btnTts;
    private Button btnChimeSound;
    private Button btnShowDisplay;
    private Button btnTimeFormat;
    private Button btnRestart;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = new Prefs(this);

        statusView = (TextView) findViewById(R.id.tvStatus);
        warningView = (TextView) findViewById(R.id.tvWarning);
        warningView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPermissionDialog("去授权");
            }
        });
        btnEnabled = (Button) findViewById(R.id.btnEnabled);
        btnInterval = (Button) findViewById(R.id.btnInterval);
        btnSeconds = (Button) findViewById(R.id.btnSeconds);
        btnOnlyOff = (Button) findViewById(R.id.btnOnlyOff);
        btnSpeak = (Button) findViewById(R.id.btnSpeak);
        btnQuietEnabled = (Button) findViewById(R.id.btnQuietEnabled);
        btnQuiet = (Button) findViewById(R.id.btnQuiet);
        btnChimeVolume = (Button) findViewById(R.id.btnChimeVolume);
        btnSpeechRate = (Button) findViewById(R.id.btnSpeechRate);
        btnTts = (Button) findViewById(R.id.btnTts);
        btnChimeSound = (Button) findViewById(R.id.btnChimeSound);
        btnShowDisplay = (Button) findViewById(R.id.btnShowDisplay);
        btnTimeFormat = (Button) findViewById(R.id.btnTimeFormat);
        btnRestart = (Button) findViewById(R.id.btnRestart);
        Button btnTestVoice = (Button) findViewById(R.id.btnTestVoice);
        Button btnAutostart = (Button) findViewById(R.id.btnAutostart);
        Button btnSelfTest = (Button) findViewById(R.id.btnSelfTest);
        Button btnSound = (Button) findViewById(R.id.btnSound);
        Button btnTest = (Button) findViewById(R.id.btnTest);
        Button btnPermission = (Button) findViewById(R.id.btnPermission);
        Button btnDisplay = (Button) findViewById(R.id.btnDisplay);
        Button btnStop = (Button) findViewById(R.id.btnStop);

        btnEnabled.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.setEnabled(!prefs.isEnabled());
                if (prefs.isEnabled()) {
                    Scheduler.scheduleNext(MainActivity.this);
                    startClockService();
                } else {
                    Scheduler.cancel(MainActivity.this);
                }
                refresh();
            }
        });

        btnInterval.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showIntervalDialog();
            }
        });

        btnSeconds.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int cur = prefs.getDisplaySeconds();
                int next = DURATIONS[0];
                for (int i = 0; i < DURATIONS.length; i++) {
                    if (DURATIONS[i] == cur) {
                        next = DURATIONS[(i + 1) % DURATIONS.length];
                        break;
                    }
                }
                prefs.setDisplaySeconds(next);
                refresh();
            }
        });

        btnOnlyOff.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.setOnlyWhenScreenOff(!prefs.isOnlyWhenScreenOff());
                refresh();
            }
        });

        btnRestart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                restartChime();
            }
        });

        btnSpeak.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.setSpeak(!prefs.isSpeak());
                refresh();
            }
        });

        btnQuietEnabled.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.setQuietEnabled(!prefs.isQuietEnabled());
                refresh();
            }
        });

        btnQuiet.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showQuietManager();
            }
        });

        btnChimeVolume.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showVolumeDialog();
            }
        });

        btnSpeechRate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showRateDialog();
            }
        });

        btnSound.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_SOUND_SETTINGS));
                } catch (Throwable t) {
                    ClockOverlay.openAppDetails(MainActivity.this);
                }
            }
        });

        btnTts.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent("com.android.settings.TTS_SETTINGS"));
                } catch (Throwable t) {
                    ClockOverlay.openAppDetails(MainActivity.this);
                }
            }
        });

        btnChimeSound.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.setChimeSound(!prefs.isChimeSound());
                refresh();
            }
        });

        btnShowDisplay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.setShowDisplay(!prefs.isShowDisplay());
                refresh();
            }
        });

        btnTimeFormat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.set24Hour(!prefs.is24Hour());
                refresh();
            }
        });

        btnTestVoice.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Chime.playSound(MainActivity.this, prefs);
                Toast.makeText(MainActivity.this,
                        "正在播放：提示音一遍 → 语音报时 → 提示音一遍\n"
                                + "（这台电视查不到任何语音引擎，用的是 APK 内置的离线中文语音）",
                        Toast.LENGTH_LONG).show();
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        refresh();
                    }
                }, 3000L);
            }
        });

        btnAutostart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAutoStartSettings();
            }
        });

        btnSelfTest.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Scheduler.scheduleSelfTest(MainActivity.this, 60000L);
                Toast.makeText(MainActivity.this,
                        "已排定 60 秒后触发。现在请按电源键让电视熄屏，60 秒后看看电视会不会自己亮屏报时。\n"
                                + "如果没亮屏：按电源键唤醒电视，回到本应用看『上次触发』——"
                                + "默认是「只出声不显示」：到点会响一遍提示音并念出时间。\n"
                                + "显示『已响提示音并播报时间语音』说明一切正常；"
                                + "显示『已点亮屏幕并显示时间』说明连熄屏也能点亮；"
                                + "显示『不允许应用点亮』说明这台机器的系统限制了应用点屏；"
                                + "显示『无』说明闹钟被系统拦住了。",
                        Toast.LENGTH_LONG).show();
            }
        });

        btnTest.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Chime.showNow(MainActivity.this);
            }
        });

        btnPermission.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPermissionDialog();
            }
        });

        btnDisplay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 这台小米电视没有 android.settings.DISPLAY_SETTINGS 这个入口，
                // 依次尝试：系统显示设置 → 小米电视"显示与声音" → 小米电视设置首页，
                // 全都不行才退回到本应用的详情页。
                openDisplaySettings();
            }
        });

        btnStop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.setEnabled(false);
                Scheduler.cancel(MainActivity.this);
                try {
                    Intent i = new Intent(MainActivity.this, ClockService.class)
                            .setAction(ClockService.ACTION_STOP);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(i);
                    } else {
                        startService(i);
                    }
                } catch (Throwable ignored) {
                    // 忽略
                }
                refresh();
            }
        });

        startClockService();
        Tts.ensure(this);
        refresh();
        if (!prefs.isWizardDone()) {
            prefs.setWizardDone(true);
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    showWizardDialog();
                }
            }, 800);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 每次打开应用都顺手把闹钟重新登记一遍：
        // 小米在切到别的应用时会把本应用连同精确闹钟一起清掉，
        // 用户回到本应用时这里就能立刻恢复。
        try {
            if (prefs.isEnabled()) {
                Scheduler.scheduleNext(this);
                startClockService();
            }
        } catch (Throwable ignored) {
            // 忽略
        }
        refresh();
    }

    /** 一键重新开始报时：重排闹钟 + 拉起常驻服务。 */
    private void restartChime() {
        try {
            prefs.setEnabled(true);
            Scheduler.scheduleNext(this);
            Scheduler.scheduleWatchdog(this);
            startClockService();
            refresh();
            Toast.makeText(this, "已重新排定闹钟，下次报时 "
                            + Scheduler.nextTriggerText(this, prefs.getIntervalMinutes()),
                    Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "重排失败：" + t, Toast.LENGTH_LONG).show();
        }
    }

    private void startClockService() {
        try {
            Intent i = new Intent(this, ClockService.class).setAction(ClockService.ACTION_START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(i);
            } else {
                startService(i);
            }
        } catch (Throwable ignored) {
            // 某些系统禁止后台启动服务，忽略
        }
    }

    private void refresh() {
        boolean enabled = prefs.isEnabled();
        btnEnabled.setText(enabled ? R.string.value_on : R.string.value_off);
        btnInterval.setText("每 " + formatInterval(prefs.getIntervalMinutes()));
        btnSeconds.setText(prefs.getDisplaySeconds() + " 秒");
        btnOnlyOff.setText(prefs.isOnlyWhenScreenOff() ? R.string.value_on : R.string.value_off);
        btnSpeak.setText(prefs.isSpeak() ? R.string.value_on : R.string.value_off);
        btnQuietEnabled.setText(prefs.isQuietEnabled() ? R.string.value_on : R.string.value_off);
        btnQuiet.setText(quietSummary());
        btnChimeVolume.setText(volumeText(prefs.getChimeVolume()));
        btnSpeechRate.setText(rateText(prefs.getSpeechRate()));
        btnTts.setText(ChimeVoice.available(this) ? "内置离线语音" : Tts.statusText());
        btnChimeSound.setText(prefs.isChimeSound() ? "柔和提示音" : "关");
        btnShowDisplay.setText(prefs.isShowDisplay() ? "开（显示时间）" : "关（只出声）");
        btnTimeFormat.setText(prefs.is24Hour() ? "24 小时制" : "12 小时制");
        btnRestart.setText("重新排闹钟");

        StringBuilder sb = new StringBuilder();
        sb.append("状态：").append(enabled ? "已开启" : "已关闭").append('\n');
        if (enabled) {
            sb.append("下次报时：").append(Scheduler.nextTriggerText(this, prefs.getIntervalMinutes())).append('\n');
        }
        long last = prefs.getLastTrigger();
        if (last > 0) {
            java.text.SimpleDateFormat fmt =
                    new java.text.SimpleDateFormat("M月d日 HH:mm:ss", Locale.CHINA);
            sb.append("上次触发：").append(fmt.format(new java.util.Date(last))).append("  ")
                    .append(prefs.getLastResult()).append('\n');
        } else {
            sb.append("上次触发：无（若一直是\"无\"，说明电视已关机、系统离线，应用无法唤醒，请改用熄屏）\n");
        }
        sb.append("报时间隔：").append(prefs.getIntervalMinutes()).append(" 分钟    ")                .append("显示时长：").append(prefs.getDisplaySeconds()).append(" 秒\n");
        sb.append("报时显示：").append(prefs.isShowDisplay() ? "开（同时弹出时间画面，熄屏时会自动点亮电视）" : "关（只出声，不弹画面）")
                .append('\n');
        sb.append("电视使用中也报时：")
                .append(prefs.isOnlyWhenScreenOff() ? "否（只在息屏时报）" : "是（开着别的应用也照常整点报）")
                .append('\n');
        sb.append("免打扰：").append(quietSummary()).append('\n');
        sb.append("报时音量：").append(volumeText(prefs.getChimeVolume()))
                .append(prefs.getChimeVolume() < 0 ? "（用电视系统音量）" : "（仅播报时临时生效，播完自动恢复）")
                .append('\n');
        sb.append("语音报时：").append(prefs.isSpeak() ? "开" : "关")
                .append("（用 APK 内置的离线中文语音，不依赖电视引擎）").append('\n');
        sb.append("语音制式：").append(prefs.is24Hour()
                        ? "24 小时制（现在时间 十点三十分）"
                        : "12 小时制（现在时间 晚上 十点三十分）")
                .append('\n');
        sb.append("上次播报：").append(prefs.getLastSpeak()).append('\n');
        sb.append("悬浮窗权限：")
                .append(Permissions.canDrawOverlays(this) ? "已授权" : "未授权（必须授权，否则无法亮屏报时）").append('\n');
        sb.append("精确闹钟：")
                .append(Permissions.canScheduleExact(this) ? "允许" : "未允许（Android 12+ 需要）").append('\n');
        sb.append("电池优化：")
                .append(Permissions.isIgnoringBatteryOptimizations(this) ? "已加入白名单" : "未加入（建议加入，否则后台可能被杀）");
        statusView.setText(sb.toString());

        StringBuilder warn = new StringBuilder();
        if (!Permissions.canDrawOverlays(this)) {
            warn.append("⚠ 悬浮窗权限未授权：电视亮着时只能用全屏页覆盖（会盖住当前画面）。点这里去授权 →\n");
        }
        if (!Tts.isReady()) {
            warn.append("ℹ 这台电视查不到任何语音引擎（无 TTS 服务），")
                    .append("已改用 APK 内置的离线中文语音：到点会念「现在十点三十分」。\n");
        }
        if (prefs.getLastResult().contains("不允许")) {
            warn.append("⚠ 上次报时没能把熄屏的电视点亮：这台机器的系统限制了应用点屏，")
                    .append("待机（熄屏）时只能出声；电视本来就亮着时仍会显示时间。\n");
        }
        if (enabled && last > 0) {
            long gap = System.currentTimeMillis() - last;
            long limit = Math.max(3L, prefs.getIntervalMinutes() * 3L) * 60000L;
            if (gap > limit) {
                warn.append("⚠ 已经 ").append(gap / 60000).append(" 分钟没有报时，")
                        .append("多半是小米在切到别的应用时把本应用连同闹钟一起清掉了。")
                        .append("点「重新开始报时」一键恢复。\n");
            }
        }
        if (!Permissions.isIgnoringBatteryOptimizations(this)) {
            warn.append("⚠ 未加入电池优化白名单：小米可能在后台杀掉本应用，闹钟会失效。点这里去授权 →\n");
        }
        if (warn.length() > 0) {
            warningView.setText(warn.toString());
            warningView.setVisibility(View.VISIBLE);
        } else {
            warningView.setVisibility(View.GONE);
        }
    }

    /** 首次运行的授权向导。 */
    private void showWizardDialog() {
        new AlertDialog.Builder(this)
                .setTitle("首次使用：请先完成授权")
                .setMessage("熄屏报时依赖几项系统授权，建议逐个打开并允许：\n\n"
                        + "① 悬浮窗 —— 必须，否则熄屏后弹不出时间\n"
                        + "④ 小米自启动 / 省电策略 —— 不加白名单，闹钟会被系统直接拦掉\n"
                        + "⑤ 后台弹出界面 —— 否则全屏报时页会被拦\n"
                        + "③ 忽略电池优化 —— 防止后台被杀\n\n"
                        + "点下面任意一项即可跳到对应的系统设置页。")
                .setPositiveButton("去授权", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        showPermissionDialog("权限与授权");
                    }
                })
                .setNegativeButton("以后再说", null)
                .show();
    }

    /** 免打扰时段摘要，例如 22:00-08:00 / 3 个时段 / 已关闭。 */
    private String quietSummary() {
        if (!prefs.isQuietEnabled()) {
            return "已关闭";
        }
        List<QuietPeriod> list = prefs.getQuietPeriods();
        if (list.isEmpty()) {
            return "未设置";
        }
        if (list.size() == 1) {
            QuietPeriod p = list.get(0);
            if (!p.enabled) {
                return p.format() + "（已停用）";
            }
            return p.format() + (prefs.isQuietNow() ? "（生效中）" : "");
        }
        return list.size() + " 个时段";
    }

    /** 把分钟数转成人话：60 -> 1 小时，45 -> 45 分钟。 */
    private static String formatInterval(int minutes) {
        if (minutes > 0 && minutes % 60 == 0) {
            return (minutes / 60) + " 小时";
        }
        return minutes + " 分钟";
    }

    /** 报时间隔设置对话框：数字滚轮 + 常用快捷值。 */
    private void showIntervalDialog() {
        View view = getLayoutInflater().inflate(R.layout.dialog_interval, null);
        final NumberPicker picker = (NumberPicker) view.findViewById(R.id.npInterval);
        picker.setMinValue(MIN_INTERVAL);
        picker.setMaxValue(MAX_INTERVAL);
        int current = prefs.getIntervalMinutes();
        if (current < MIN_INTERVAL || current > MAX_INTERVAL) {
            current = 30;
        }
        picker.setValue(current);
        picker.setWrapSelectorWheel(false);
        picker.setFormatter(new NumberPicker.Formatter() {
            @Override
            public String format(int value) {
                return formatInterval(value);
            }
        });

        ((Button) view.findViewById(R.id.btnPreset15)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                picker.setValue(15);
            }
        });
        ((Button) view.findViewById(R.id.btnPreset30)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                picker.setValue(30);
            }
        });
        ((Button) view.findViewById(R.id.btnPreset60)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                picker.setValue(60);
            }
        });
        ((Button) view.findViewById(R.id.btnPreset120)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                picker.setValue(120);
            }
        });

        new AlertDialog.Builder(this)
                .setTitle("设置报时间隔")
                .setView(view)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        int value = picker.getValue();
                        if (value < MIN_INTERVAL || value > MAX_INTERVAL) {
                            value = 30;
                        }
                        prefs.setIntervalMinutes(value);
                        prefs.resetAnchor();
                        Scheduler.scheduleNext(MainActivity.this);
                        refresh();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------------- 音量与语速 ----------------

    private static final int[] VOLUME_LEVELS = {-1, 25, 50, 75, 100};
    private static final float[] SPEECH_RATES = {0.8f, 1.0f, 1.2f};

    private static String volumeText(int percent) {
        if (percent < 0) {
            return "跟随系统";
        }
        return percent + "%";
    }

    private static String rateText(float rate) {
        if (rate <= 0.85f) {
            return "慢";
        }
        if (rate >= 1.15f) {
            return "快";
        }
        return "正常";
    }

    private void showVolumeDialog() {
        final int current = prefs.getChimeVolume();
        String[] items = new String[]{
                "跟随系统音量（默认）",
                "25%（很轻）",
                "50%（偏轻）",
                "75%（正常偏大）",
                "100%（最大）"
        };
        int checked = 0;
        for (int i = 0; i < VOLUME_LEVELS.length; i++) {
            if (VOLUME_LEVELS[i] == current) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("报时音量")
                .setSingleChoiceItems(items, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        prefs.setChimeVolume(VOLUME_LEVELS[which]);
                        refresh();
                        dialog.dismiss();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showRateDialog() {
        final float current = prefs.getSpeechRate();
        String[] items = new String[]{"慢（0.8 倍）", "正常（1.0 倍）", "快（1.2 倍）"};
        int checked = 1;
        for (int i = 0; i < SPEECH_RATES.length; i++) {
            if (Math.abs(SPEECH_RATES[i] - current) < 0.05f) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("报时语速")
                .setSingleChoiceItems(items, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        prefs.setSpeechRate(SPEECH_RATES[which]);
                        refresh();
                        dialog.dismiss();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------------- 免打扰时段管理 ----------------

    private void showQuietManager() {
        final List<QuietPeriod> list = prefs.getQuietPeriods();
        String[] items = new String[list.size() + 1];
        for (int i = 0; i < list.size(); i++) {
            QuietPeriod p = list.get(i);
            items[i] = p.format() + (p.enabled ? "  已开启" : "  已停用");
        }
        items[list.size()] = "＋ 添加新的免打扰时段";
        new AlertDialog.Builder(this)
                .setTitle("免打扰时段")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which < list.size()) {
                            showPeriodEditor(which);
                        } else {
                            List<QuietPeriod> current = prefs.getQuietPeriods();
                            current.add(new QuietPeriod(22 * 60, 8 * 60, true));
                            prefs.setQuietPeriods(current);
                            refresh();
                            showPeriodEditor(current.size() - 1);
                        }
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void showPeriodEditor(final int index) {
        final List<QuietPeriod> list = prefs.getQuietPeriods();
        if (index < 0 || index >= list.size()) {
            return;
        }
        final QuietPeriod p = list.get(index);
        String[] items = new String[]{
                "开始时间：" + QuietPeriod.formatMinute(p.start),
                "结束时间：" + QuietPeriod.formatMinute(p.end),
                p.enabled ? "停用该时段" : "启用该时段",
                "删除该时段"
        };
        new AlertDialog.Builder(this)
                .setTitle("免打扰时段 " + p.format())
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        switch (which) {
                            case 0:
                                new TvTimePicker(MainActivity.this, p.start / 60, p.start % 60,
                                        "选择开始时间", new TvTimePicker.OnTimePicked() {
                                            @Override
                                            public void onPicked(int hour, int minute) {
                                                p.start = hour * 60 + minute;
                                                prefs.setQuietPeriods(list);
                                                refresh();
                                                showPeriodEditor(index);
                                            }
                                        }).show();
                                break;
                            case 1:
                                new TvTimePicker(MainActivity.this, p.end / 60, p.end % 60,
                                        "选择结束时间", new TvTimePicker.OnTimePicked() {
                                            @Override
                                            public void onPicked(int hour, int minute) {
                                                p.end = hour * 60 + minute;
                                                prefs.setQuietPeriods(list);
                                                refresh();
                                                showPeriodEditor(index);
                                            }
                                        }).show();
                                break;
                            case 2:
                                p.enabled = !p.enabled;
                                prefs.setQuietPeriods(list);
                                refresh();
                                showPeriodEditor(index);
                                break;
                            default:
                                list.remove(index);
                                prefs.setQuietPeriods(list);
                                refresh();
                                break;
                        }
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    // ---------------- 权限引导 ----------------

    private void showPermissionDialog() {
        showPermissionDialog("权限与授权");
    }

    private void showPermissionDialog(String title) {
        String[] items = new String[]{
                "① 悬浮窗权限（必须）",
                "② 精确闹钟权限",
                "③ 忽略电池优化（后台保活）",
                "④ 小米自启动 / 省电策略（必须）",
                "⑤ 小米权限管理（后台弹出界面、TTS 服务）",
                "⑥ 应用信息"
        };
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        switch (which) {
                            case 0:
                                ClockOverlay.openOverlaySettings(MainActivity.this);
                                break;
                            case 1:
                                openExactAlarmSettings();
                                break;
                            case 2:
                                openBatterySettings();
                                break;
                            case 3:
                                openAutoStartSettings();
                                break;
                            case 4:
                                openMiuiPermissionEditor();
                                break;
                            default:
                                ClockOverlay.openAppDetails(MainActivity.this);
                                break;
                        }
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    /** 小米权限管理页（后台弹出界面、TTS 服务等）。 */
    private void openMiuiPermissionEditor() {
        try {
            Intent intent = new Intent("miui.intent.action.APP_PERM_EDITOR");
            intent.putExtra("extra:packageName", getPackageName());
            intent.putExtra("extra:permissionName", "android.permission.SYSTEM_ALERT_WINDOW");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            return;
        } catch (Throwable ignored) {
            // 退回到另一种写法
        }
        try {
            Intent intent = new Intent();
            intent.setClassName("com.miui.securitycenter",
                    "com.miui.permcenter.permissions.PermissionsEditorActivity");
            intent.putExtra("extra:packageName", getPackageName());
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Throwable t) {
            ClockOverlay.openAppDetails(this);
        }
    }

    /**
     * 打开电视的显示设置（用来改"熄屏时间"）。
     * 这台小米电视没有 android.settings.DISPLAY_SETTINGS 这个标准入口，
     * 所以依次尝试几个真实存在的页面，都不行才退回到本应用详情页。
     */
    private void openDisplaySettings() {
        String[][] targets = new String[][]{
                {null, Settings.ACTION_DISPLAY_SETTINGS},
                {"com.xiaomi.mitv.settings", "com.xiaomi.mitv.settings.entry.DisplaySoundActivity"},
                {"com.xiaomi.mitv.settings", "com.xiaomi.mitv.settings.entry.MainActivity"},
                {"com.android.tv.settings", "com.android.tv.settings.MainSettings"},
        };
        for (int i = 0; i < targets.length; i++) {
            try {
                Intent intent = new Intent();
                if (targets[i][0] != null) {
                    intent.setClassName(targets[i][0], targets[i][1]);
                } else {
                    intent.setAction(targets[i][1]);
                }
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                return;
            } catch (Throwable ignored) {
                // 换下一个
            }
        }
        ClockOverlay.openAppDetails(MainActivity.this);
    }

    private void openAutoStartSettings() {
        // 小米/红米电视的自启动白名单页面，这里直接跳过去
        try {
            Intent intent = new Intent("miui.intent.action.POWER_HIDE_MODE_APP_LIST");
            intent.setClassName("com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Throwable t) {
            try {
                Intent intent = new Intent("miui.intent.action.POWER_HIDE_MODE_APP_LIST");
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            } catch (Throwable t2) {
                ClockOverlay.openAppDetails(MainActivity.this);
            }
        }
    }

    private void openExactAlarmSettings() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } else {
                ClockOverlay.openAppDetails(this);
            }
        } catch (Throwable t) {
            ClockOverlay.openAppDetails(this);
        }
    }

    private void openBatterySettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Throwable t2) {
                ClockOverlay.openAppDetails(this);
            }
        }
    }
}

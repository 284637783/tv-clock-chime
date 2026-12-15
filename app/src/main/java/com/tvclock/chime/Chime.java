package com.tvclock.chime;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import android.view.WindowManager;

/** 报时总控。 */
public final class Chime {

    private static final String TAG = "TVClock";
    private static final Handler handler = new Handler(Looper.getMainLooper());

    private Chime() {
    }

    /** 闹钟触发。 */
    public static void onAlarmTrigger(Context context) {
        onAlarmTrigger(context, false);
    }

    /** 闹钟触发。ignoreQuiet=true 时忽略免打扰与"仅息屏时报时"（唤醒自测用）。 */
    public static void onAlarmTrigger(Context context, boolean ignoreQuiet) {
        Context app = context.getApplicationContext();
        Prefs prefs = new Prefs(app);
        if (!prefs.isEnabled()) {
            return;
        }
        if (!ignoreQuiet) {
            if (prefs.isQuietNow()) {
                prefs.recordTrigger(System.currentTimeMillis(), "免打扰时段，已跳过");
                return;
            }
            if (prefs.isOnlyWhenScreenOff() && isScreenOn(app)) {
                prefs.recordTrigger(System.currentTimeMillis(), "电视正在使用中，已跳过");
                return;
            }
        }
        show(app, prefs.getDisplaySeconds());
    }

    /** 用户手动触发一次（立即试一次）。手动测试不受免打扰限制。 */
    public static void showNow(Context context) {
        Context app = context.getApplicationContext();
        Prefs prefs = new Prefs(app);
        show(app, prefs.getDisplaySeconds());
    }

    private static void show(Context app, int seconds) {
        Prefs prefs = new Prefs(app);
        boolean screenOn = isScreenOn(app);
        boolean wantDisplay = prefs.isShowDisplay();

        // 默认"只报时、不显示"：半夜电视自己亮起来吓人一跳，声音最不打扰。
        // 打开「报时显示画面」后，亮屏用悬浮窗、熄屏用全屏页（系统代为点亮）。
        boolean activityStarted = false;
        boolean overlayShown = false;
        // 面板是否真的被点亮了（点了不代表亮，要复查）
        final boolean[] panelLit = new boolean[]{false};
        if (wantDisplay) {
            if (screenOn) {
                // 屏幕本来就亮着：用悬浮窗盖一下当前画面，不打断正在看的节目；
                // 悬浮窗不可用时再拉全屏页。
                if (ClockOverlay.hasPermission(app)) {
                    overlayShown = ClockOverlay.show(app, seconds);
                } else {
                    Log.w(TAG, "overlay permission NOT granted, fallback to activity");
                }
                if (!overlayShown) {
                    activityStarted = startClockActivity(app, seconds);
                }
            } else {
                // 熄屏：拉起带 turnScreenOn 标记的全屏时钟页，
                // 系统会替我们把面板唤醒（实测 PowerManagerService:
                // "Waking up from sleep reason=android.server.am:TURN_ON:turnScreenOnFlag"）。
                activityStarted = startClockActivity(app, seconds);
                final int sec = seconds;
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (isScreenOn(app)) {
                            panelLit[0] = true;
                            return;
                        }
                        // 还没亮：再试一次"注入电源键"（只有装成系统应用、
                        // 拿到 INJECT_EVENTS 才有效，普通安装会被系统静默丢弃）
                        if (ScreenWaker.togglePower(app)) {
                            handler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    if (isScreenOn(app)) {
                                        panelLit[0] = true;
                                        showDisplay(app, sec);
                                    } else {
                                        Log.w(TAG, "wake request did not light the panel");
                                    }
                                }
                            }, 700L);
                        } else {
                            Log.w(TAG, "wake request did not light the panel");
                        }
                    }
                }, 900L);
            }
            // 兜底：全屏 Intent 通知，由系统负责点亮屏幕并拉起全屏时钟页
            ChimeNotifier.postFullScreen(app, seconds);
        } else {
            // 只报时：确保上一次残留的画面被收掉
            ClockOverlay.hide();
            ChimeNotifier.cancel(app);
        }

        playSound(app, prefs);

        Log.i(TAG, "show: display=" + wantDisplay + " screenOn=" + screenOn
                + " activity=" + activityStarted + " overlay=" + overlayShown);

        // 是我们把面板点亮的：显示结束后再按一次电源键，把屏幕按回待机
        // （只有装成系统应用、注入了电源键事件才有效；普通安装这一步是空操作）
        if (wantDisplay && !screenOn) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    // 复查确认面板确实亮过才按回去；没亮说明这次注入是空操作，
                    // 再按一次反而可能把刚被别的途径点亮的屏幕关掉
                    if (panelLit[0]) {
                        ScreenWaker.togglePower(app);
                    }
                }
            }, (seconds + 1) * 1000L);
        }

        // 2.5 秒后回看屏幕到底有没有被点亮，把真实结果记到"上次触发"里
        final Prefs p = prefs;
        final boolean wasOn = screenOn;
        final boolean showed = wantDisplay;
        final long at = System.currentTimeMillis();
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                boolean lit = isScreenOn(app);
                String msg;
                if (!showed) {
                    msg = "已响提示音并播报时间语音";
                } else if (wasOn) {
                    msg = "电视本来就亮着，已显示时间";
                } else if (lit) {
                    msg = "已点亮屏幕并显示时间";
                } else {
                    msg = "已响提示音并播报时间语音（本机 ROM 不允许应用点亮熄屏的屏幕）";
                }
                p.recordTrigger(at, msg);
            }
        }, 2500L);
    }

    /** 面板已经亮着：把时间画面显示出来（悬浮窗优先，全屏页兜底）。 */
    private static void showDisplay(Context app, int seconds) {
        boolean overlayShown = false;
        boolean activityStarted = false;
        try {
            if (ClockOverlay.hasPermission(app)) {
                overlayShown = ClockOverlay.show(app, seconds);
            } else {
                Log.w(TAG, "overlay permission NOT granted, fallback to activity");
            }
            if (!overlayShown) {
                activityStarted = startClockActivity(app, seconds);
            }
            Log.i(TAG, "display shown: overlay=" + overlayShown + " activity=" + activityStarted);
        } catch (Throwable t) {
            Log.w(TAG, "show display failed: " + t);
        }
    }

    /** 直接拉起全屏时钟页。返回是否成功发起。 */
    private static boolean startClockActivity(Context app, int seconds) {
        try {
            Intent intent = new Intent(app, ClockActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TASK
                    | Intent.FLAG_ACTIVITY_NO_USER_ACTION
                    // 让系统知道这一页需要把面板点亮
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
            intent.putExtra(ClockActivity.EXTRA_DURATION_MS, seconds * 1000L);
            app.startActivity(intent);
            Log.i(TAG, "clock activity started directly");
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "fallback activity failed: " + t);
            return false;
        }
    }

    /**
     * 报时声音编排：
     *   提示音 1 遍 → 间隔 → 语音报"现在 X 点 Y 分" → 还原音量
     * 语音优先用 APK 内置的离线中文语音（这台电视没有 TTS 引擎），
     * 万一资源缺失再退回电视自己的 TTS；两者都没有就只响提示音。
     */
    public static void playSound(final Context app, final Prefs prefs) {
        final boolean wantVoice = prefs.isSpeak();
        final boolean builtIn = wantVoice && ChimeVoice.available(app);
        final boolean systemTts = wantVoice && !builtIn && Tts.isReady();

        int chimeMs = 0;
        if (prefs.isChimeSound()) {
            chimeMs = ChimeSound.play(app, prefs, 1);
        }

        if (builtIn || systemTts) {
            final int first = chimeMs;
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    int voiceMs = 0;
                    String what;
                    if (builtIn) {
                        voiceMs = ChimeVoice.playNow(app, prefs.is24Hour());
                        what = voiceMs > 0 ? "已播报时间语音" : "内置语音播放失败";
                    } else {
                        what = Tts.speakTime(app, prefs);
                    }
                    final long voice = voiceMs;
                    // 播完语音再还原音量（提示音只响这一遍，不再补第二遍）
                    handler.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            AudioCtl.restore();
                        }
                    }, voice > 0 ? voice + 120 : 120);
                    prefs.recordSpeak(what + (first > 0 ? "；提示音 1 遍" : ""));
                }
            }, first > 0 ? first + 260 : 0);
        } else if (chimeMs > 0) {
            // 没有语音：只响这一遍提示音，播完还原音量
            final int first = chimeMs;
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    AudioCtl.restore();
                }
            }, first + 120);
            prefs.recordSpeak(wantVoice ? "无语音引擎，只响了提示音" : "语音报时已关闭，只响了提示音");
        } else if (wantVoice) {
            prefs.recordSpeak(Tts.speakTime(app, prefs));
        } else {
            prefs.recordSpeak("声音已全部关闭");
        }
    }

    private static boolean isScreenOn(Context context) {
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isInteractive();
        } catch (Throwable t) {
            return false;
        }
    }
}

package com.tvclock.chime;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 待机亮屏报时：用悬浮窗在全屏显示当前时间，几秒后自动收起并熄屏。
 * 需要"显示在其他应用上层"权限。
 */
public final class ClockOverlay {

    private static final String TAG = "TVClock";

    private static WindowManager windowManager;
    private static View rootView;
    private static PowerManager.WakeLock wakeLock;
    private static Context appContext;

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Runnable dismissTask = new Runnable() {
        @Override
        public void run() {
            hide();
        }
    };

    private ClockOverlay() {
    }

    public static boolean hasPermission(Context context) {
        return Permissions.canDrawOverlays(context);
    }

    /** 显示报时画面，seconds 秒后自动消失。返回 false 表示悬浮窗不可用。 */
    public static boolean show(Context context, int seconds) {
        Context app = context.getApplicationContext();
        appContext = app;
        handler.removeCallbacks(dismissTask);
        hide();

        wakeScreen(app);

        try {
            windowManager = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
            if (windowManager == null) {
                throw new IllegalStateException("no window manager");
            }
            rootView = buildView(app, new Runnable() {
                @Override
                public void run() {
                    hide();
                }
            });
            int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    type,
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                            | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
                            | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                            | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                            | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    android.graphics.PixelFormat.RGBA_8888);
            params.gravity = Gravity.CENTER;
            windowManager.addView(rootView, params);
        } catch (Throwable t) {
            Log.w(TAG, "overlay failed: " + t);
            rootView = null;
            windowManager = null;
            return false;
        }
        Log.i(TAG, "overlay shown, auto hide in " + seconds + "s");
        handler.postDelayed(dismissTask, Math.max(1500L, seconds * 1000L));
        return true;
    }

    /** 收起报时画面并释放唤醒锁。 */
    public static void hide() {
        handler.removeCallbacks(dismissTask);
        if (appContext != null) {
            // 全屏通知如果还没来得及拉起全屏页，这里作废，避免过一会儿又弹一次
            ChimeNotifier.cancel(appContext);
        }
        if (rootView != null && windowManager != null) {
            try {
                windowManager.removeView(rootView);
            } catch (Throwable ignored) {
                // 已经移除
            }
        }
        rootView = null;
        windowManager = null;
        if (wakeLock != null) {
            try {
                if (wakeLock.isHeld()) {
                    wakeLock.release();
                }
            } catch (Throwable ignored) {
                // 忽略
            }
            wakeLock = null;
        }
    }

    /** 点亮屏幕。 */
    @SuppressWarnings("deprecation")
    private static void wakeScreen(Context context) {
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm == null) {
                return;
            }
            if (pm.isInteractive()) {
                return;
            }
            wakeLock = pm.newWakeLock(
                    PowerManager.FULL_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "tvclock:chime");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire(60 * 1000L);
        } catch (Throwable t) {
            Log.w(TAG, "wake lock failed: " + t);
        }
    }

    @SuppressLint("SetTextI18n")
    static View buildView(Context context, final Runnable onDismiss) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.BLACK);
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);

        Date now = new Date();
        boolean use24Hour = new Prefs(context).is24Hour();

        TextView time = new TextView(context);
        time.setText(formatTime(now, use24Hour));
        time.setTextColor(0xFFC3CAD2);
        time.setTextSize(TypedValue.COMPLEX_UNIT_SP, 120f);
        time.setGravity(Gravity.CENTER);
        time.setIncludeFontPadding(false);
        root.addView(time);

        TextView date = new TextView(context);
        date.setText(new SimpleDateFormat("yyyy年M月d日 EEEE", Locale.CHINA).format(now));
        date.setTextColor(0xFF76808A);
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f);
        date.setGravity(Gravity.CENTER);
        root.addView(date);

        TextView hint = new TextView(context);
        hint.setText("按任意键关闭");
        hint.setTextColor(0xFF4E565F);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(context, 48);
        root.addView(hint, lp);

        root.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (keyCode == KeyEvent.KEYCODE_BACK
                        || keyCode == KeyEvent.KEYCODE_HOME
                        || keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                        || keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                        || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                        || keyCode == KeyEvent.KEYCODE_DPAD_UP
                        || keyCode >= KeyEvent.KEYCODE_F1) {
                    if (onDismiss != null) {
                        onDismiss.run();
                    }
                    return true;
                }
                return false;
            }
        });
        root.requestFocus();
        return root;
    }

    static int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics());
    }

    /**
     * 格式化时间。24 小时制：10:03；12 小时制：下午10:03。
     * 时段划分与应用里的语音播报保持一致：上午 0-11、下午 12-17、晚上 18-23。
     */
    static String formatTime(Date date, boolean use24Hour) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTime(date);
        int hour = c.get(java.util.Calendar.HOUR_OF_DAY);
        int minute = c.get(java.util.Calendar.MINUTE);
        if (use24Hour) {
            return String.format(Locale.CHINA, "%02d:%02d", hour, minute);
        }
        int h12 = hour % 12;
        if (h12 == 0) {
            h12 = 12;
        }
        String period = (hour < 12) ? "上午" : (hour < 18 ? "下午" : "晚上");
        return String.format(Locale.CHINA, "%s%d:%02d", period, h12, minute);
    }

    /** 打开悬浮窗授权页。 */
    public static void openOverlaySettings(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable t) {
            openAppDetails(context);
        }
    }

    static void openAppDetails(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable ignored) {
            // 忽略
        }
    }
}

package com.tvclock.chime;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * 唤醒能力探针。
 *
 * 逐条尝试所有"应用侧能用的点亮屏幕"手段，每一步之后读一次
 * PowerManager.isInteractive()，把结论写进 logcat，方便在真机上
 * 一次性判定这台机器到底支持哪一种唤醒方式。
 *
 * 触发方式：adb shell am broadcast -a com.tvclock.chime.WAKETEST
 */
public final class WakeLab {

    private static final String TAG = "TVClock";

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final List<PowerManager.WakeLock> held = new ArrayList<PowerManager.WakeLock>();

    private static Context app;
    private static PowerManager pm;

    private static final String[] STEPS = {
            "partial",
            "screenBright",
            "fullWake",
            "screenDim",
            "powerManagerWakeUp",
            "startActivity",
            "fullScreenNotification",
            "overlay",
            "brightnessWrite",
            "injectPowerKey",
    };

    private WakeLab() {
    }

    public static void run(Context context) {
        app = context.getApplicationContext();
        pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
        Log.i(TAG, "WAKELAB ===== start, interactive=" + interactive());
        step(0);
    }

    private static void step(final int index) {
        if (index >= STEPS.length) {
            Log.i(TAG, "WAKELAB ===== end, interactive=" + interactive());
            releaseAll();
            return;
        }
        final String name = STEPS[index];
        Log.i(TAG, "WAKELAB step " + index + " [" + name + "] before, interactive=" + interactive());
        try {
            runStep(name);
        } catch (Throwable t) {
            Log.w(TAG, "WAKELAB step [" + name + "] threw: " + t);
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                Log.i(TAG, "WAKELAB step " + index + " [" + name + "] after, interactive=" + interactive());
                step(index + 1);
            }
        }, 1800L);
    }

    private static void runStep(String name) {
        if ("partial".equals(name)) {
            hold(PowerManager.PARTIAL_WAKE_LOCK, "tvclock:lab.partial");
        } else if ("screenBright".equals(name)) {
            hold(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "tvclock:lab.bright");
        } else if ("fullWake".equals(name)) {
            hold(PowerManager.FULL_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "tvclock:lab.full");
        } else if ("screenDim".equals(name)) {
            hold(PowerManager.SCREEN_DIM_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "tvclock:lab.dim");
        } else if ("powerManagerWakeUp".equals(name)) {
            // PowerManager.wakeUp() 是隐藏 API，需要 DEVICE_POWER 权限，用反射试一下
            try {
                java.lang.reflect.Method m = PowerManager.class.getMethod("wakeUp");
                m.invoke(pm);
                Log.i(TAG, "WAKELAB PowerManager.wakeUp() ok");
            } catch (Throwable t) {
                Throwable cause = (t instanceof java.lang.reflect.InvocationTargetException)
                        ? t.getCause() : t;
                Log.w(TAG, "WAKELAB PowerManager.wakeUp() failed: " + cause);
            }
        } else if ("startActivity".equals(name)) {
            Intent intent = new Intent(app, ClockActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TASK
                    | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
            intent.putExtra(ClockActivity.EXTRA_DURATION_MS, 30000L);
            app.startActivity(intent);
        } else if ("fullScreenNotification".equals(name)) {
            ChimeNotifier.postFullScreen(app, 10);
        } else if ("overlay".equals(name)) {
            ClockOverlay.show(app, 10);
        } else if ("brightnessWrite".equals(name)) {
            Settings.System.putInt(app.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 255);
            Settings.System.putInt(app.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
        } else if ("injectPowerKey".equals(name)) {
            injectKey(KeyEvent.KEYCODE_POWER);
            injectKey(KeyEvent.KEYCODE_WAKEUP);
        }
    }

    /** 用 Instrumentation 注入按键事件，只有系统应用才有 INJECT_EVENTS 权限。 */
    private static void injectKey(final int keyCode) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Instrumentation inst = new Instrumentation();
                    inst.sendKeySync(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
                    inst.sendKeySync(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
                    Log.i(TAG, "WAKELAB inject key " + keyCode + " ok");
                } catch (Throwable t) {
                    Log.w(TAG, "WAKELAB inject key " + keyCode + " failed: " + t);
                }
            }
        }, "wklab-inject").start();
    }

    private static void hold(int flags, String tag) {
        if (pm == null) {
            return;
        }
        PowerManager.WakeLock lock = pm.newWakeLock(flags, tag);
        lock.setReferenceCounted(false);
        lock.acquire(60 * 1000L);
        held.add(lock);
        Log.i(TAG, "WAKELAB hold wakelock " + tag + " flags=" + flags + " held=" + lock.isHeld());
    }

    private static void releaseAll() {
        for (PowerManager.WakeLock lock : held) {
            try {
                if (lock.isHeld()) {
                    lock.release();
                }
            } catch (Throwable ignored) {
                // 忽略
            }
        }
        held.clear();
    }

    private static boolean interactive() {
        try {
            return pm != null && pm.isInteractive();
        } catch (Throwable t) {
            return false;
        }
    }
}

package com.tvclock.chime;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputEvent;
import android.view.KeyEvent;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * 用「注入电源键事件」的方式点亮 / 熄灭面板（**备用通路**）。
 *
 * 主通路已经打通：在 AndroidManifest 里给全屏时钟页声明
 * `android:turnScreenOn="true"` + `android:showWhenLocked="true"`，
 * 拉起它时 Intent 再带 `FLAG_TURN_SCREEN_ON`，系统会自己把面板唤醒
 * （实测 PowerManagerService: Waking up from sleep ... turnScreenOnFlag）。
 *
 * 这里保留的是第二条通路：直接注入一次 KEYCODE_POWER。
 * 限制：注入输入事件需要 `android.permission.INJECT_EVENTS`，
 * 该权限是 signature|privileged，普通应用拿不到。
 * 而且这台 MIUI 电视会把普通应用的注入事件**静默丢弃**——
 * `injectInputEvent()` 依然返回 true，很有欺骗性，
 * 所以调用方必须自己复查面板是否真的亮了，不能只看返回值。
 * 只有把本应用装成系统应用（刷 root 固件 + 放进 /system/priv/app
 * 并声明 INJECT_EVENTS），这条通路才真正有效。
 */
public final class ScreenWaker {

    private static final String TAG = "TVClock";

    private ScreenWaker() {
    }

    /**
     * 模拟一次电源键（等价于按遥控器的电源键：亮↔灭）。
     *
     * @return true 表示事件确实注入成功（面板会被系统点亮/熄灭）；
     *         false 表示没有权限或不支持，普通应用基本都会返回 false。
     */
    public static boolean togglePower(Context context) {
        try {
            Class<?> imClass = Class.forName("android.hardware.input.InputManager");
            Object im = imClass.getMethod("getInstance").invoke(null);
            Method inject = imClass.getMethod("injectInputEvent", InputEvent.class, int.class);
            long now = SystemClock.uptimeMillis();
            KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_POWER, 0);
            KeyEvent up = new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_POWER, 0);
            // 0 = INJECT_INPUT_EVENT_MODE_ASYNC
            //
            // 注意：注入权限不足时，系统**不会**抛 SecurityException，
            // 只是让 injectInputEvent() 返回 false（原生层直接拒绝并打日志）。
            // 所以必须检查返回值，否则会误判成"注入成功"，面板其实一点没亮。
            boolean okDown = Boolean.TRUE.equals(inject.invoke(im, down, 0));
            boolean okUp = Boolean.TRUE.equals(inject.invoke(im, up, 0));
            if (!okDown || !okUp) {
                Log.i(TAG, "inject power key unavailable (needs INJECT_EVENTS, i.e. install as system app): "
                        + "permission denied, injectInputEvent returned false");
                return false;
            }
            Log.i(TAG, "power key injected");
            return true;
        } catch (Throwable t) {
            Throwable cause = (t instanceof InvocationTargetException && t.getCause() != null)
                    ? t.getCause() : t;
            Log.i(TAG, "inject power key unavailable (needs INJECT_EVENTS, i.e. install as system app): "
                    + cause);
            return false;
        }
    }
}

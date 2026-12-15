package com.tvclock.chime;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.KeyEvent;
import android.view.Window;
import android.view.WindowManager;

/**
 * 没有悬浮窗权限时的兜底全屏时钟页。
 */
public class ClockActivity extends Activity {

    public static final String EXTRA_DURATION_MS = "duration_ms";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable closer;
    private PowerManager.WakeLock wakeLock;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        // 点亮屏幕的关键标记组合：TURN_SCREEN_ON 让系统把面板唤醒，
        // DISMISS_KEYGUARD/SHOW_WHEN_LOCKED 允许在全屏页上面直接显示。
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        // 只有屏幕真的被点亮了才让悬浮窗退位；否则悬浮窗继续兜底
        if (isInteractive()) {
            ClockOverlay.hide();
        }
        setContentView(ClockOverlay.buildView(this, new Runnable() {
            @Override
            public void run() {
                finish();
            }
        }));

        long duration = 5000L;
        if (getIntent() != null) {
            duration = getIntent().getLongExtra(EXTRA_DURATION_MS, 5000L);
        }
        closer = new Runnable() {
            @Override
            public void run() {
                finish();
            }
        };
        handler.postDelayed(closer, Math.max(1500L, duration));
        acquireWakeLock();
    }

    @SuppressWarnings("deprecation")
    private void acquireWakeLock() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm == null) {
                return;
            }
            // FULL_WAKE_LOCK 在部分厂商 ROM 上仍然能真正把面板点亮，
            // SCREEN_BRIGHT_WAKE_LOCK 从 API 17 起基本被当作普通锁处理。
            wakeLock = pm.newWakeLock(
                    PowerManager.FULL_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "tvclock:activity");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire(60 * 1000L);
        } catch (Throwable ignored) {
            // 忽略
        }
    }

    private boolean isInteractive() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            return pm != null && pm.isInteractive();
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        finish();
        return true;
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(closer);
        ChimeNotifier.cancel(this);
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
        super.onDestroy();
    }
}

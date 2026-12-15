package com.tvclock.chime;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

/**
 * 状态变化看门狗广播。
 *
 * 屏幕亮灭、用户解锁、时间被改动、包被替换——这些时刻系统一定会
 * 给我们一次唤醒机会。在这里重新登记精确闹钟并把前台服务拉起来，
 * 就能把"进程被小米清掉 → 闹钟丢失 → 再也不响"的链路自动接上，
 * 用户下次打开电视时基本察觉不到。
 */
public class WatchdogReceiver extends BroadcastReceiver {

    private static final String TAG = "TVClock";

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            Prefs prefs = new Prefs(context);
            if (!prefs.isEnabled()) {
                return;
            }
            String action = intent == null ? "" : String.valueOf(intent.getAction());
            Scheduler.scheduleNext(context);
            Scheduler.scheduleWatchdog(context);

            // 把前台服务拉回来
            Intent svc = new Intent(context, ClockService.class).setAction(ClockService.ACTION_START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(svc);
            } else {
                context.startService(svc);
            }
            Log.i(TAG, "watchdog broadcast: " + action + " -> alarm re-armed");
        } catch (Throwable t) {
            Log.w(TAG, "watchdog broadcast failed", t);
        }
    }
}

package com.tvclock.chime;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** 闹钟触发入口：亮屏报时，然后立刻排下一次。 */
public class AlarmReceiver extends BroadcastReceiver {

    private static final String TAG = "TVClock";

    /** 调试用广播：逐条测试各种唤醒手段。 */
    public static final String ACTION_WAKELAB = "com.tvclock.chime.WAKETEST";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        Log.i(TAG, "alarm received, action=" + action + " screenInteractive="
                + isScreenOn(context));
        if (Scheduler.ACTION_SELFTEST.equals(action)) {
            // 唤醒自测：走同样的显示链路，但不受免打扰限制，也不改动正常排程
            Chime.onAlarmTrigger(context, true);
            return;
        }
        if (ACTION_WAKELAB.equals(action)) {
            // 唤醒能力探针：只在调试时用
            WakeLab.run(context);
            return;
        }
        Chime.onAlarmTrigger(context);
        Scheduler.scheduleNext(context);
    }

    private static boolean isScreenOn(Context context) {
        try {
            android.os.PowerManager pm = (android.os.PowerManager)
                    context.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isInteractive();
        } catch (Throwable t) {
            return false;
        }
    }
}

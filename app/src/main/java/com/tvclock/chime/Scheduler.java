package com.tvclock.chime;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * 精确闹钟调度。
 *
 * 触发时刻按"从当天 00:00 起每 N 分钟"对齐：
 * N=30 -> 00:00 / 00:30 / 01:00 ...（和以前一样在整点、半点报时）
 * N=23 -> 00:00 / 00:23 / 00:46 / 01:09 ...
 * N=90 -> 00:00 / 01:30 / 03:00 ...
 *
 * 对齐基准（anchor）会持久化，重启或换进程后节奏不变；
 * 用户修改间隔时重置基准，立即按新间隔重新对齐。
 */
public final class Scheduler {

    private static final String TAG = "TVClock";
    private static final int REQUEST_CODE = 1001;
    private static final int REQUEST_CODE_TEST = 1002;
    /** 看门狗任务 ID。 */
    private static final int WATCHDOG_JOB_ID = 2001;
    /** 看门狗心跳间隔：10 分钟。 */
    private static final long WATCHDOG_INTERVAL_MS = 10 * 60 * 1000L;
    public static final String ACTION_TRIGGER = "com.tvclock.chime.TRIGGER";
    public static final String ACTION_SELFTEST = "com.tvclock.chime.SELFTEST";

    private Scheduler() {
    }

    /** 排下一次闹钟。 */
    public static void scheduleNext(Context context) {
        Context app = context.getApplicationContext();
        Prefs prefs = new Prefs(app);
        if (!prefs.isEnabled()) {
            cancel(app);
            return;
        }
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        long triggerAt = nextTriggerAt(app, prefs.getIntervalMinutes());
        PendingIntent pi = pendingIntent(app, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        // setAlarmClock 是系统认可的"闹钟"类型：不受 Doze / 省电策略限制，
        // 能把设备从 suspend 里唤醒，还会在状态栏显示下一次闹钟。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try {
                Intent showIntent = new Intent(app, MainActivity.class);
                PendingIntent showPi = PendingIntent.getActivity(app, 1003, showIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerAt, showPi), pi);
                Log.i(TAG, "alarm set via setAlarmClock at " + triggerAt
                        + " (interval=" + prefs.getIntervalMinutes() + "min)");
                scheduleWatchdog(app);
                return;
            } catch (Throwable t) {
                Log.w(TAG, "setAlarmClock failed, fallback to exact alarm", t);
            }
        }

        boolean exact = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            exact = am.canScheduleExactAlarms();
        }
        try {
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                Log.w(TAG, "exact alarm not permitted, fallback to inexact");
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            Log.w(TAG, "security exception on exact alarm, fallback to inexact");
        }
        scheduleWatchdog(app);
    }

    /**
     * 排一次看门狗任务：由系统的 JobScheduler 持有，进程被杀也不会消失。
     * 每 10 分钟跑一次，负责把被系统清掉的精确闹钟重新登记一遍。
     */
    public static void scheduleWatchdog(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return;
        }
        try {
            Context app = context.getApplicationContext();
            JobScheduler js = (JobScheduler) app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) {
                return;
            }
            JobInfo.Builder b = new JobInfo.Builder(WATCHDOG_JOB_ID,
                    new ComponentName(app, ChimeJobService.class));
            b.setMinimumLatency(WATCHDOG_INTERVAL_MS);
            b.setOverrideDeadline(WATCHDOG_INTERVAL_MS + 5 * 60 * 1000L);
            b.setPersisted(true);
            js.schedule(b.build());
        } catch (Throwable t) {
            Log.w(TAG, "watchdog job schedule failed", t);
        }
    }

    /** 取消看门狗任务（报时总开关关闭时用）。 */
    public static void cancelWatchdog(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return;
        }
        try {
            Context app = context.getApplicationContext();
            JobScheduler js = (JobScheduler) app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js != null) {
                js.cancel(WATCHDOG_JOB_ID);
            }
        } catch (Throwable ignored) {
            // 忽略
        }
    }

    public static void cancel(Context context) {
        Context app = context.getApplicationContext();
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            cancelWatchdog(app);
            return;
        }
        am.cancel(pendingIntent(app, PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE));
        cancelWatchdog(app);
    }

    /** 下一次报时的绝对时刻（毫秒）。 */
    public static long nextTriggerAt(Context context, int intervalMinutes) {
        Context app = context.getApplicationContext();
        Prefs prefs = new Prefs(app);
        int step = intervalMinutes <= 0 ? 30 : intervalMinutes;
        long stepMs = step * 60000L;
        long now = System.currentTimeMillis();

        long anchor = prefs.getAnchor();
        if (anchor <= 0) {
            anchor = nextMultipleFromMidnight(now, stepMs);
            prefs.setAnchor(anchor);
        }
        long next = anchor;
        while (next <= now) {
            next += stepMs;
        }
        return next;
    }

    /** 下一次报时的可读时间，例如 23:00。 */
    public static String nextTriggerText(Context context, int intervalMinutes) {
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", Locale.CHINA);
        return fmt.format(new Date(nextTriggerAt(context, intervalMinutes)));
    }

    /** 从当天 00:00 起，向上取第一个 stepMs 的整数倍。 */
    private static long nextMultipleFromMidnight(long now, long stepMs) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long dayStart = c.getTimeInMillis();
        long k = (now - dayStart) / stepMs + 1;
        long next = dayStart + k * stepMs;
        if (next <= now) {
            next += stepMs;
        }
        return next;
    }

    static PendingIntent pendingIntent(Context ctx, int flags) {
        Intent intent = new Intent(ctx, AlarmReceiver.class).setAction(ACTION_TRIGGER);
        return PendingIntent.getBroadcast(ctx, REQUEST_CODE, intent, flags);
    }

    /**
     * 排一个 60 秒后的唤醒自测。
     * 用的是和正式报时完全一样的闹钟通道，触发后由 AlarmReceiver 走同一条显示链路，
     * 因此能直接验证"电视能不能被闹钟唤醒"。
     */
    public static void scheduleSelfTest(Context context, long delayMillis) {
        try {
            Context app = context.getApplicationContext();
            AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            long triggerAt = System.currentTimeMillis() + delayMillis;
            Intent intent = new Intent(app, AlarmReceiver.class).setAction(ACTION_SELFTEST);
            PendingIntent pi = PendingIntent.getBroadcast(app, REQUEST_CODE_TEST, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                try {
                    Intent showIntent = new Intent(app, MainActivity.class);
                    PendingIntent showPi = PendingIntent.getActivity(app, 1004, showIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerAt, showPi), pi);
                    return;
                } catch (Throwable ignored) {
                    // 退回精确闹钟
                }
            }
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        } catch (Throwable t) {
            Log.w(TAG, "self test schedule failed", t);
        }
    }
}

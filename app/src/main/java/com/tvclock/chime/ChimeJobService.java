package com.tvclock.chime;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

/**
 * 看门狗任务（JobScheduler）。
 *
 * 背景：这台小米电视一旦切到别的应用，MIUI 就会把本应用的进程连同它注册的
 * 精确闹钟一起清掉（实测：进程消失、AlarmManager 里只剩一条停在 00:00 的
 * 过期残留，此后再无任何定时触发，直到用户手动打开应用才恢复）。
 *
 * 对策：除了进程内的定时重排，再加一条**由系统调度**的链路 ——
 * JobScheduler 的任务由系统的 JobSchedulerService 持有，不随应用进程被杀而消失，
 * 每 10 分钟跑一次，作用是重新登记精确闹钟并把前台服务拉起来。
 * 闹钟被清掉后，最多 10 分钟就会自动恢复。
 */
public class ChimeJobService extends JobService {

    private static final String TAG = "TVClock";

    @Override
    public boolean onStartJob(JobParameters params) {
        try {
            Prefs prefs = new Prefs(this);
            if (prefs.isEnabled()) {
                // 重新登记精确闹钟（进程被杀后系统里那条多半已经没了）
                Scheduler.scheduleNext(this);
                // 把前台服务拉回来，继续维持常驻
                Intent svc = new Intent(this, ClockService.class).setAction(ClockService.ACTION_START);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(svc);
                } else {
                    startService(svc);
                }
                Log.i(TAG, "watchdog job ran, alarm re-armed");
            }
        } catch (Throwable t) {
            Log.w(TAG, "watchdog job failed", t);
        }
        // 接着排下一次，形成心跳
        Scheduler.scheduleWatchdog(this);
        // 工作已经同步做完，不需要系统再重试
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        // 被系统打断时要求重试
        return true;
    }
}

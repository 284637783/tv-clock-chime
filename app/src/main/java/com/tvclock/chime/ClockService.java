package com.tvclock.chime;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * 前台常驻服务：让进程在后台存活，小米电视的省电策略不会把报时干掉。
 */
public class ClockService extends Service {

    public static final String ACTION_START = "com.tvclock.chime.SERVICE_START";
    public static final String ACTION_STOP = "com.tvclock.chime.SERVICE_STOP";

    private static final String CHANNEL_ID = "tvclock_status";
    private static final int NOTIFICATION_ID = 4101;

    /** 进程内看门狗：每 3 分钟重新登记一次精确闹钟。 */
    private static final long WATCHDOG_MS = 3 * 60 * 1000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean userStopped;

    private final Runnable watchdog = new Runnable() {
        @Override
        public void run() {
            try {
                Prefs prefs = new Prefs(ClockService.this);
                if (prefs.isEnabled()) {
                    // 重新登记闹钟：进程内也定期做一次，防止系统悄悄把闹钟摘掉
                    Scheduler.scheduleNext(ClockService.this);
                    updateNotification();
                }
            } catch (Throwable ignored) {
                // 忽略
            }
            handler.postDelayed(this, WATCHDOG_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        handler.postDelayed(watchdog, 30 * 1000L);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            userStopped = true;
            stopSelf();
            return START_NOT_STICKY;
        }
        startForeground(NOTIFICATION_ID, buildNotification());
        Scheduler.scheduleNext(this);
        handler.removeCallbacks(watchdog);
        handler.postDelayed(watchdog, 30 * 1000L);
        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // 用户把卡片划掉了：重新排闹钟并把自己拉回来
        try {
            Prefs prefs = new Prefs(this);
            if (prefs.isEnabled()) {
                Scheduler.scheduleNext(this);
                Intent svc = new Intent(this, ClockService.class).setAction(ACTION_START);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(svc);
                } else {
                    startService(svc);
                }
            }
        } catch (Throwable ignored) {
            // 忽略
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(watchdog);
        // 服务被杀也要保证闹钟还在（小米清后台时会连闹钟一起清掉）
        try {
            Prefs prefs = new Prefs(this);
            if (!userStopped && prefs.isEnabled()) {
                Scheduler.scheduleNext(this);
            }
        } catch (Throwable ignored) {
            // 忽略
        }
        try {
            stopForeground(true);
        } catch (Throwable ignored) {
            // 忽略
        }
        super.onDestroy();
    }

    private void updateNotification() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(NOTIFICATION_ID, buildNotification());
            }
        } catch (Throwable ignored) {
            // 忽略
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "报时状态", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("显示报时开关状态与下次报时时间");
            channel.setShowBadge(false);
            nm.createNotificationChannel(channel);
        } catch (Throwable ignored) {
            // 忽略
        }
    }

    private Notification buildNotification() {
        Prefs prefs = new Prefs(this);
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stop = new Intent(this, ClockService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = prefs.isEnabled() ? "报时运行中" : "报时已关闭";
        StringBuilder sb = new StringBuilder();
        if (prefs.isEnabled()) {
            sb.append("每 ").append(prefs.getIntervalMinutes()).append(" 分钟报时，下次 ")
                    .append(Scheduler.nextTriggerText(this, prefs.getIntervalMinutes()));
            if (prefs.isQuietNow()) {
                sb.append("（免打扰时段内不报）");
            }
            long last = prefs.getLastTrigger();
            if (last > 0) {
                sb.append("｜上次 ")
                        .append(new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.CHINA)
                                .format(new java.util.Date(last)))
                        .append(" ")
                        .append(prefs.getLastResult());
            } else {
                sb.append("｜尚未触发过");
            }
        } else {
            sb.append("点击回到应用重新开启");
        }
        String text = sb.toString();

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
            builder.setPriority(Notification.PRIORITY_LOW);
        }
        builder.setSmallIcon(R.drawable.ic_stat_chime)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setShowWhen(false)
                .setContentIntent(openPi)
                .addAction(new Notification.Action.Builder(null, "停止报时", stopPi).build());
        return builder.build();
    }
}

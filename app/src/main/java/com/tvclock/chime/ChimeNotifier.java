package com.tvclock.chime;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 全屏通知兜底。
 *
 * 悬浮窗被系统屏保盖住、或者没有悬浮窗权限时，
 * 用"全屏 Intent 通知"让系统自己点亮屏幕并拉起全屏时钟页。
 * 这是 Android 官方的"闹钟把用户叫醒"通道，不需要悬浮窗权限。
 */
public final class ChimeNotifier {

    private static final String CHANNEL_ID = "tvclock_chime";
    private static final int NOTIFICATION_ID = 4202;

    private ChimeNotifier() {
    }

    public static void postFullScreen(Context context, int seconds) {
        try {
            Context app = context.getApplicationContext();
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            createChannel(app, nm);

            Intent intent = new Intent(app, ClockActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TASK
                    | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
            intent.putExtra(ClockActivity.EXTRA_DURATION_MS, seconds * 1000L);
            PendingIntent pi = PendingIntent.getActivity(app, 1002, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            String now = new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date());
            Notification.Builder builder;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder = new Notification.Builder(app, CHANNEL_ID);
            } else {
                builder = new Notification.Builder(app);
                builder.setPriority(Notification.PRIORITY_MAX);
            }
            builder.setSmallIcon(R.drawable.ic_stat_chime)
                    .setContentTitle("现在 " + now)
                    .setContentText("电视报时")
                    .setFullScreenIntent(pi, true)
                    .setAutoCancel(true)
                    .setOngoing(false)
                    .setWhen(System.currentTimeMillis())
                    .setShowWhen(false);
            nm.notify(NOTIFICATION_ID, builder.build());
        } catch (Throwable ignored) {
            // 通知发不出去也不影响悬浮窗显示
        }
    }

    public static void cancel(Context context) {
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(NOTIFICATION_ID);
            }
        } catch (Throwable ignored) {
            // 忽略
        }
    }

    private static void createChannel(Context app, NotificationManager nm) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        try {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "报时提醒", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("到点时全屏显示时间");
            channel.setSound(null, null);
            channel.enableVibration(false);
            channel.setShowBadge(false);
            nm.createNotificationChannel(channel);
        } catch (Throwable ignored) {
            // 忽略
        }
    }
}

package com.tvclock.chime;

import android.content.Context;
import android.content.res.Resources;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.Calendar;

/**
 * 内置的离线中文报时语音。
 *
 * 小米定制电视（实测 MiTV-NSOP0 / Android 9）**没有任何 TTS 引擎**：
 *   pm query-services -a android.intent.action.TTS_SERVICE  ->  No services found
 *   cmd tts list-engines                                ->  Can't find service: tts
 * 所以标准 TextToSpeech 永远绑不上引擎，语音播报在这类机型上不可能实现。
 *
 * 解决办法：把中文报时语音**预先合成好打进 APK**（tools/gen_voice_neural.py）：
 *   now.mp3      "现在时间"
 *   h00..h23     "零点"…"二十三点"        （24 小时制）
 *   h12_01..h12_12 "一点"…"十二点"         （12 小时制）
 *   am / pm / night "上午" / "下午" / "晚上"（12 小时制的时段词）
 *   m00..m59     "整"、"一分"…"五十九分"
 *
 * 播"现在时间十点三十分"就是 now + h10 + m30 三段用 MediaPlayer.setNextMediaPlayer 首尾相接，
 * 12 小时制时多一段时段词（now + 晚上 + h12_11 + m30）。
 * 完全离线，不依赖电视上的任何语音能力。
 */
public final class ChimeVoice {

    private static final String TAG = "TVClock";
    private static final Handler handler = new Handler(Looper.getMainLooper());

    private ChimeVoice() {
    }

    /** 语音资源是否打包在 APK 里。 */
    public static boolean available(Context context) {
        return findRaw(context, "now") != 0;
    }

    /** 播报当前时间，返回播报时长（毫秒）；0 表示不可用。 */
    public static int playNow(Context context, boolean use24Hour) {
        Calendar c = Calendar.getInstance();
        return play(context, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), use24Hour);
    }

    /** 播报指定时刻，返回播报时长（毫秒）；0 表示不可用。 */
    public static int play(Context context, int hour, int minute, boolean use24Hour) {
        Context app = context.getApplicationContext();
        hour = ((hour % 24) + 24) % 24;
        minute = ((minute % 60) + 60) % 60;

        String hourRes;
        String periodRes = null;
        if (use24Hour) {
            hourRes = String.format("h%02d", hour);
        } else {
            int h12 = hour % 12;
            if (h12 == 0) {
                h12 = 12;
            }
            hourRes = String.format("h12_%02d", h12);
            // 上午 0-11 点、下午 12-17 点、晚上 18-23 点
            periodRes = (hour < 12) ? "am" : (hour < 18 ? "pm" : "night");
        }

        int idNow = findRaw(app, "now");
        int idHour = findRaw(app, hourRes);
        int idMin = findRaw(app, minuteName(minute));
        int idPeriod = periodRes == null ? 0 : findRaw(app, periodRes);
        if (idNow == 0 || idHour == 0 || idMin == 0 || (periodRes != null && idPeriod == 0)) {
            Log.w(TAG, "voice resources missing (now=" + idNow + " hour=" + idHour
                    + " minute=" + idMin + " period=" + idPeriod + ")");
            return 0;
        }

        int[] ids;
        if (periodRes == null) {
            ids = new int[]{idNow, idHour, idMin};
        } else {
            ids = new int[]{idNow, idPeriod, idHour, idMin};
        }

        MediaPlayer[] players = new MediaPlayer[ids.length];
        try {
            int total = 0;
            for (int i = 0; i < ids.length; i++) {
                players[i] = MediaPlayer.create(app, ids[i]);
                if (players[i] == null) {
                    Log.w(TAG, "voice MediaPlayer.create failed at " + i);
                    releaseAll(players);
                    return 0;
                }
                total += players[i].getDuration();
            }
            for (int i = 0; i < players.length - 1; i++) {
                players[i].setNextMediaPlayer(players[i + 1]);
            }
            players[0].start();
            Log.i(TAG, "voice playing: " + (use24Hour ? "24h " : "12h ") + hour + ":" + minute
                    + " (" + total + "ms)");
            releaseLater(players, total);
            return total;
        } catch (Throwable t) {
            Log.w(TAG, "voice playback failed: " + t);
            releaseAll(players);
            return 0;
        }
    }

    private static void releaseLater(final MediaPlayer[] players, long delayMs) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                releaseAll(players);
            }
        }, Math.max(0L, delayMs + 300L));
    }

    private static void releaseAll(MediaPlayer[] players) {
        if (players == null) {
            return;
        }
        for (MediaPlayer p : players) {
            if (p == null) {
                continue;
            }
            try {
                p.reset();
            } catch (Throwable ignored) {
                // 忽略
            }
            try {
                p.release();
            } catch (Throwable ignored) {
                // 忽略
            }
        }
    }

    private static int findRaw(Context context, String name) {
        try {
            Resources res = context.getResources();
            return res.getIdentifier(name, "raw", context.getPackageName());
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String minuteName(int minute) {
        int m = minute % 60;
        if (m < 0) {
            m += 60;
        }
        return String.format("m%02d", m);
    }
}

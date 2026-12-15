package com.tvclock.chime;

import android.content.Context;
import android.media.AudioManager;
import android.os.Build;

/**
 * 报时音量的临时接管：
 * 设定具体百分比时，只在播报的那几秒把媒体流音量调上去，播完（或超时）自动还原
 * 用户原本的音量和静音状态。
 */
public final class AudioCtl {

    private static int savedVolume = -1;
    private static boolean savedMuted;
    private static Context lastContext;

    private AudioCtl() {
    }

    /** percent &lt; 0 表示"跟随系统"，不做任何修改。 */
    public static void apply(Context context, int percent) {
        if (percent < 0) {
            return;
        }
        try {
            Context app = context.getApplicationContext();
            AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) {
                return;
            }
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            if (max <= 0) {
                return;
            }
            if (savedVolume < 0) {
                savedVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                savedMuted = am.isStreamMute(AudioManager.STREAM_MUSIC);
                lastContext = app;
            }
            int target = Math.round(max * (percent / 100f));
            if (target < 0) {
                target = 0;
            }
            if (target > max) {
                target = max;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setStreamMute(AudioManager.STREAM_MUSIC, false);
            }
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
        } catch (Throwable ignored) {
            // 音量改不成了也不影响报时
        }
    }

    /** 还原用户原本的音量与静音状态。 */
    public static void restore() {
        if (savedVolume < 0 || lastContext == null) {
            return;
        }
        try {
            AudioManager am = (AudioManager) lastContext.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, savedVolume, 0);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setStreamMute(AudioManager.STREAM_MUSIC, savedMuted);
                }
            }
        } catch (Throwable ignored) {
            // 忽略
        }
        savedVolume = -1;
        lastContext = null;
    }
}

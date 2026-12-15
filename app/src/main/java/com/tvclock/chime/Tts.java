package com.tvclock.chime;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 语音报时。
 *
 * 关键点：
 * 1. Android 11+ 必须在 manifest 里用 <queries> 声明 TTS_SERVICE，否则绑定不到引擎；
 * 2. 小米定制系统常移除 AOSP TTS 服务，所以这里把引擎状态显式暴露给界面，
 *    并且在没有引擎时由 ChimeSound 播放本地提示音兜底；
 * 3. 音量用 AudioCtl 临时接管，播完自动还原。
 */
public final class Tts {

    private static final String TAG = "TVClock";
    private static final String UTTERANCE_ID = "tvclock-chime";

    private static TextToSpeech tts;
    private static boolean ready;
    private static int initStatus = -1;
    private static int langStatus = -1;
    private static int engineCount = -1;

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Runnable restoreTask = new Runnable() {
        @Override
        public void run() {
            AudioCtl.restore();
        }
    };

    private Tts() {
    }

    /** 初始化引擎（幂等）。 */
    public static void ensure(Context context) {
        if (tts != null) {
            return;
        }
        try {
            Context app = context.getApplicationContext();
            tts = new TextToSpeech(app, new TextToSpeech.OnInitListener() {
                @Override
                public void onInit(int status) {
                    initStatus = status;
                    ready = status == TextToSpeech.SUCCESS;
                    Log.i(TAG, "tts onInit status=" + status + " ready=" + ready);
                    if (!ready) {
                        Log.w(TAG, "tts init failed, status=" + status);
                        return;
                    }
                    try {
                        engineCount = tts.getEngines().size();
                    } catch (Throwable ignored) {
                        engineCount = -1;
                    }
                    langStatus = pickChinese();
                    try {
                        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                            @Override
                            public void onStart(String utteranceId) {
                            }

                            @Override
                            public void onDone(String utteranceId) {
                                AudioCtl.restore();
                            }

                            @Override
                            public void onError(String utteranceId) {
                                AudioCtl.restore();
                            }

                            @Override
                            public void onError(String utteranceId, int errorCode) {
                                AudioCtl.restore();
                            }
                        });
                    } catch (Throwable ignored) {
                        // 忽略
                    }
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "tts create failed: " + t);
            ready = false;
        }
    }

    private static int pickChinese() {
        int best = TextToSpeech.LANG_NOT_SUPPORTED;
        Locale[] candidates = new Locale[]{
                Locale.SIMPLIFIED_CHINESE, Locale.CHINA, Locale.CHINESE, Locale.getDefault()
        };
        for (Locale locale : candidates) {
            int result = tts.isLanguageAvailable(locale);
            if (result >= TextToSpeech.LANG_AVAILABLE) {
                tts.setLanguage(locale);
                return result;
            }
            if (result > best) {
                best = result;
            }
        }
        return best;
    }

    public static boolean isReady() {
        return ready && tts != null && langStatus >= TextToSpeech.LANG_AVAILABLE;
    }

    /** 给界面显示的引擎状态。 */
    public static String statusText() {
        if (tts == null) {
            return "未初始化";
        }
        if (initStatus == -1) {
            return "初始化中…";
        }
        if (!ready) {
            if (engineCount == 0) {
                return "电视没有可用的语音引擎";
            }
            return "语音引擎初始化失败（状态码 " + initStatus + "）";
        }
        if (langStatus == TextToSpeech.LANG_MISSING_DATA) {
            return "引擎可用，但缺中文语音数据";
        }
        if (langStatus == TextToSpeech.LANG_NOT_SUPPORTED) {
            return "该引擎不支持中文语音";
        }
        if (langStatus < TextToSpeech.LANG_AVAILABLE) {
            return "语音引擎状态异常";
        }
        return "正常";
    }

    /** 播报当前时间，返回结果描述。 */
    public static String speakTime(Context context, Prefs prefs) {
        try {
            Context app = context.getApplicationContext();
            ensure(app);
            if (tts == null || !ready) {
                return "引擎未就绪";
            }
            tts.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            tts.setSpeechRate(prefs.getSpeechRate());
            AudioCtl.apply(app, prefs.getChimeVolume());
            int r = tts.speak(buildText(), TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID);
            handler.removeCallbacks(restoreTask);
            handler.postDelayed(restoreTask, 20000L);
            if (r != TextToSpeech.SUCCESS) {
                AudioCtl.restore();
                return "播报失败（错误码 " + r + "）";
            }
            return "已播报";
        } catch (Throwable t) {
            AudioCtl.restore();
            Log.w(TAG, "speak failed: " + t);
            return "播报异常";
        }
    }

    /** 主动恢复音量（例如用户手动关闭报时画面时）。 */
    public static void restoreVolume() {
        handler.removeCallbacks(restoreTask);
        AudioCtl.restore();
    }

    private static String buildText() {
        Date now = new Date();
        String hour = new SimpleDateFormat("H", Locale.CHINA).format(now);
        String minute = new SimpleDateFormat("m", Locale.CHINA).format(now);
        return "现在时间是" + hour + "点" + minute + "分";
    }
}

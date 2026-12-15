package com.tvclock.chime;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * 本地生成的报时提示音（不依赖系统语音引擎）。
 *
 * 电视上常常没有可用的 TTS 引擎（小米定制系统常移除 AOSP TTS 服务），
 * 这时至少要有一声柔和的"叮"，让人知道到点了。
 *
 * 两条通路：
 *  1) AudioTrack 自己合成双音（音色更柔和）；
 *  2) AudioTrack 失败时退回 ToneGenerator（系统蜂鸣器，最兼容）。
 *
 * 两处容易踩的坑：
 *  - AudioTrack 用 MODE_STATIC 时，**写入数据之前** getState() 永远返回
 *    STATE_NO_STATIC_DATA(2)，先判状态会误判成失败 → 必须先 write 再判。
 *  - 刚起音就 stop()/release() 会把声音在瞬间掐断，表现就是"完全没声音"
 *    → 必须等播完再释放。
 *
 * 报时提示音默认只播一遍（一遍即可，不能连着响两下）。
 */
public final class ChimeSound {

    private static final String TAG = "TVClock";
    private static final int SAMPLE_RATE = 44100;

    /** 报几遍。默认 1 遍。 */
    private static final int REPEAT = 1;
    /** 每一遍之间的间隔（毫秒）。 */
    private static final int GAP_MS = 520;
    /** 每一遍里三个音的时长（毫秒）。 */
    private static final int NOTE_MS = 380;
    /** 每一遍的音数。 */
    private static final int NOTE_COUNT = 3;

    private static final Handler handler = new Handler(Looper.getMainLooper());

    private ChimeSound() {
    }

    /** 播放报时提示音（默认 1 遍），返回声音总时长（毫秒）；0 表示播放失败。 */
    public static int play(Context context, Prefs prefs) {
        return play(context, prefs, REPEAT);
    }

    /** 播放报时提示音，repeat 遍，返回声音总时长（毫秒）；0 表示播放失败。 */
    public static int play(Context context, Prefs prefs, int repeat) {
        if (repeat < 1) {
            repeat = 1;
        }
        try {
            AudioCtl.apply(context, prefs.getChimeVolume());
        } catch (Throwable t) {
            Log.w(TAG, "apply volume failed: " + t);
        }
        // 先走媒体流（音量设置作用在 STREAM_MUSIC 上），不行再退到闹铃流
        int ms = playTone(AudioAttributes.USAGE_MEDIA, repeat);
        if (ms > 0) {
            return ms;
        }
        ms = playTone(AudioAttributes.USAGE_ALARM, repeat);
        if (ms > 0) {
            return ms;
        }
        return playBeep(repeat);
    }

    private static int playTone(int usage, int repeat) {
        int oneMs = NOTE_MS * NOTE_COUNT;
        int totalMs = oneMs * repeat + GAP_MS * (repeat - 1);
        int oneFrames = SAMPLE_RATE * oneMs / 1000;
        int totalFrames = SAMPLE_RATE * totalMs / 1000;
        short[] data = new short[totalFrames];
        double[] freqs = {880.0, 1108.73, 1318.51};   // A5 -> C#6 -> E6
        for (int r = 0; r < repeat; r++) {
            int base = SAMPLE_RATE * (r * (oneMs + GAP_MS)) / 1000;
            for (int i = 0; i < oneFrames; i++) {
                double t = i / (double) SAMPLE_RATE;
                int note = (int) (t / (NOTE_MS / 1000.0));
                if (note >= NOTE_COUNT) {
                    note = NOTE_COUNT - 1;
                }
                double local = t - note * (NOTE_MS / 1000.0);
                double dur = NOTE_MS / 1000.0;
                // 软起音 + 软收音，避免"啪"的一声
                double env = Math.min(1.0, local / 0.03) * Math.min(1.0, (dur - local) / 0.15);
                double s = Math.sin(2 * Math.PI * freqs[note] * t) * env * 0.32;
                data[base + i] = (short) (s * 32767);
            }
            // 间隔部分保持 0 振幅（静音）
        }
        AudioTrack track = null;
        try {
            int minBuffer = AudioTrack.getMinBufferSize(SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            int bufferSize = Math.max(minBuffer, data.length * 2);
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            AudioFormat format = new AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build();
            track = new AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(bufferSize)
                    .build();

            // 必须先写数据再判断状态：MODE_STATIC 轨道在写入之前
            // getState() 永远是 STATE_NO_STATIC_DATA(2)，先判会误判成失败。
            int written = track.write(data, 0, data.length);
            if (written <= 0) {
                Log.w(TAG, "audiotrack write failed: " + written);
                releaseLater(track, 0L);
                return 0;
            }
            if (track.getState() != AudioTrack.STATE_INITIALIZED) {
                Log.w(TAG, "audiotrack not initialized, state=" + track.getState());
                releaseLater(track, 0L);
                return 0;
            }
            track.play();
            Log.i(TAG, "chime tone played, usage=" + usage + " frames=" + written
                    + " playState=" + track.getPlayState()
                    + " repeat=" + repeat + " totalMs=" + totalMs);
            // 播完再释放，提前 release 会把声音掐断
            releaseLater(track, totalMs + 400L);
            return totalMs;
        } catch (Throwable t) {
            Log.w(TAG, "chime tone failed: " + t);
            if (track != null) {
                releaseLater(track, 0L);
            }
            return 0;
        }
    }

    /** 兜底：系统蜂鸣器。同样播 repeat 遍，播完再 release。 */
    private static int playBeep(int repeat) {
        int[] streams = {AudioManager.STREAM_MUSIC, AudioManager.STREAM_ALARM};
        for (int stream : streams) {
            ToneGenerator tone = null;
            try {
                tone = new ToneGenerator(stream, 80);
                final ToneGenerator t = tone;
                final int times = repeat;
                tone.startTone(ToneGenerator.TONE_PROP_ACK, 400);
                for (int i = 1; i < times; i++) {
                    handler.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                t.startTone(ToneGenerator.TONE_PROP_ACK, 400);
                            } catch (Throwable ignored) {
                                // 忽略
                            }
                        }
                    }, (long) i * 620L);
                }
                Log.i(TAG, "chime beep played " + times + "x via ToneGenerator, stream=" + stream);
                releaseToneLater(tone, 620L * times);
                return 620 * times;
            } catch (Throwable t) {
                Log.w(TAG, "tone generator failed on stream " + stream + ": " + t);
                if (tone != null) {
                    try {
                        tone.release();
                    } catch (Throwable ignored) {
                        // 忽略
                    }
                }
            }
        }
        return 0;
    }

    private static void releaseLater(final AudioTrack track, long delayMs) {
        if (track == null) {
            return;
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                        track.stop();
                    }
                } catch (Throwable ignored) {
                    // 忽略
                }
                try {
                    track.release();
                } catch (Throwable ignored) {
                    // 忽略
                }
            }
        }, Math.max(0L, delayMs));
    }

    private static void releaseToneLater(final ToneGenerator tone, long delayMs) {
        if (tone == null) {
            return;
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    tone.release();
                } catch (Throwable ignored) {
                    // 忽略
                }
            }
        }, Math.max(0L, delayMs));
    }
}

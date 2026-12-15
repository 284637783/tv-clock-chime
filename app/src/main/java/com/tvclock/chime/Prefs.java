package com.tvclock.chime;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** 本地配置存储。 */
public final class Prefs {

    private static final String FILE = "tvclock";

    private static final String K_ENABLED = "enabled";
    private static final String K_INTERVAL = "interval_minutes";
    private static final String K_SECONDS = "display_seconds";
    private static final String K_ONLY_OFF = "only_when_screen_off";
    private static final String K_SPEAK = "speak";
    private static final String K_QUIET_ON = "quiet_enabled";
    private static final String K_QUIET = "quiet_periods";
    private static final String K_ANCHOR = "schedule_anchor";
    private static final String K_CHIME_VOLUME = "chime_volume";
    private static final String K_SPEECH_RATE = "speech_rate";
    private static final String K_LAST_TRIGGER = "last_trigger";
    private static final String K_LAST_RESULT = "last_result";
    private static final String K_CHIME_SOUND = "chime_sound";
    private static final String K_SHOW_DISPLAY = "show_display";
    private static final String K_24_HOUR = "time_24_hour";
    private static final String K_LAST_SPEAK = "last_speak";
    private static final String K_WIZARD = "wizard_done";

    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public boolean isEnabled() {
        return sp.getBoolean(K_ENABLED, true);
    }

    public void setEnabled(boolean value) {
        sp.edit().putBoolean(K_ENABLED, value).apply();
    }

    /** 报时间隔（分钟），取值 15 / 30 / 60。 */
    public int getIntervalMinutes() {
        return sp.getInt(K_INTERVAL, 30);
    }

    public void setIntervalMinutes(int value) {
        sp.edit().putInt(K_INTERVAL, value).apply();
    }

    /** 报时节奏的对齐基准（毫秒），0 表示尚未对齐。 */
    public long getAnchor() {
        return sp.getLong(K_ANCHOR, 0L);
    }

    public void setAnchor(long value) {
        sp.edit().putLong(K_ANCHOR, value).apply();
    }

    /** 修改间隔后重置基准，让下一次按新间隔重新对齐。 */
    public void resetAnchor() {
        setAnchor(0L);
    }

    /** 亮屏显示时长（秒）。 */
    public int getDisplaySeconds() {
        return sp.getInt(K_SECONDS, 5);
    }

    public void setDisplaySeconds(int value) {
        sp.edit().putInt(K_SECONDS, value).apply();
    }

    /**
     * 仅在息屏（电视无人观看）时报时。
     *
     * 默认关闭：也就是"电视开着别的应用、正在被人使用"时照样整点报时。
     * （用户反馈：打开别的 app 之后就不响了，多数是撞上了这个默认开启的开关。）
     */
    public boolean isOnlyWhenScreenOff() {
        return sp.getBoolean(K_ONLY_OFF, false);
    }

    public void setOnlyWhenScreenOff(boolean value) {
        sp.edit().putBoolean(K_ONLY_OFF, value).apply();
    }

    public boolean isSpeak() {
        return sp.getBoolean(K_SPEAK, true);
    }

    public void setSpeak(boolean value) {
        sp.edit().putBoolean(K_SPEAK, value).apply();
    }

    /**
     * 报时音量（百分比）。-1 表示跟随系统音量。
     * 设为具体数值时，仅在播报的那几秒临时使用，播完自动恢复原音量。
     */
    public int getChimeVolume() {
        return sp.getInt(K_CHIME_VOLUME, -1);
    }

    public void setChimeVolume(int value) {
        sp.edit().putInt(K_CHIME_VOLUME, value).apply();
    }

    /** 报时语速，1.0 为正常。 */
    public float getSpeechRate() {
        return sp.getFloat(K_SPEECH_RATE, 1.0f);
    }

    public void setSpeechRate(float value) {
        sp.edit().putFloat(K_SPEECH_RATE, value).apply();
    }

    // ---------------- 触发诊断 ----------------

    /** 记录上一次闹钟触发的时间与结果，用于在设置页判断"到底有没有被唤醒"。 */
    public void recordTrigger(long timeMillis, String result) {
        sp.edit()
                .putLong(K_LAST_TRIGGER, timeMillis)
                .putString(K_LAST_RESULT, result)
                .apply();
    }

    public long getLastTrigger() {
        return sp.getLong(K_LAST_TRIGGER, 0L);
    }

    public String getLastResult() {
        return sp.getString(K_LAST_RESULT, "");
    }

    /** 是否播放本地提示音（不依赖语音引擎）。 */
    public boolean isChimeSound() {
        return sp.getBoolean(K_CHIME_SOUND, true);
    }

    public void setChimeSound(boolean value) {
        sp.edit().putBoolean(K_CHIME_SOUND, value).apply();
    }

    /**
     * 报时是否同时显示时间画面。
     * 默认关闭（只报时、不显示）：半夜电视自己亮起来吓人一跳，声音最不打扰。
     * 打开后：电视亮着时用悬浮窗浮在当前画面上，电视熄屏时由系统代为点亮并弹出全屏时钟。
     */
    public boolean isShowDisplay() {
        return sp.getBoolean(K_SHOW_DISPLAY, false);
    }

    public void setShowDisplay(boolean value) {
        sp.edit().putBoolean(K_SHOW_DISPLAY, value).apply();
    }

    /** 语音报时用 24 小时制（默认）还是 12 小时制。 */
    public boolean is24Hour() {
        return sp.getBoolean(K_24_HOUR, true);
    }

    public void set24Hour(boolean value) {
        sp.edit().putBoolean(K_24_HOUR, value).apply();
    }

    /** 记录上一次语音播报的结果。 */
    public void recordSpeak(String result) {
        sp.edit().putString(K_LAST_SPEAK, result).apply();
    }

    public String getLastSpeak() {
        return sp.getString(K_LAST_SPEAK, "还没播报过");
    }

    /** 首次运行的授权向导是否已经走过。 */
    public boolean isWizardDone() {
        return sp.getBoolean(K_WIZARD, false);
    }

    public void setWizardDone(boolean value) {
        sp.edit().putBoolean(K_WIZARD, value).apply();
    }

    // ---------------- 免打扰时段 ----------------
    /** 免打扰总开关，默认开启。 */
    public boolean isQuietEnabled() {
        return sp.getBoolean(K_QUIET_ON, true);
    }

    public void setQuietEnabled(boolean value) {
        sp.edit().putBoolean(K_QUIET_ON, value).apply();
    }

    /** 免打扰时段列表，默认 22:00 - 08:00。 */
    public List<QuietPeriod> getQuietPeriods() {
        List<QuietPeriod> list = new ArrayList<>();
        String raw = sp.getString(K_QUIET, null);
        if (raw == null || raw.length() == 0) {
            list.add(new QuietPeriod(22 * 60, 8 * 60, true));
            return list;
        }
        String[] parts = raw.split("\\|");
        for (String part : parts) {
            String[] fields = part.split(",");
            if (fields.length != 3) {
                continue;
            }
            try {
                int start = Integer.parseInt(fields[0]);
                int end = Integer.parseInt(fields[1]);
                boolean enabled = "1".equals(fields[2]);
                if (start < 0 || start > 1439 || end < 0 || end > 1439) {
                    continue;
                }
                list.add(new QuietPeriod(start, end, enabled));
            } catch (NumberFormatException ignored) {
                // 跳过坏数据
            }
        }
        if (list.isEmpty()) {
            list.add(new QuietPeriod(22 * 60, 8 * 60, true));
        }
        return list;
    }

    public void setQuietPeriods(List<QuietPeriod> periods) {
        StringBuilder sb = new StringBuilder();
        for (QuietPeriod p : periods) {
            if (sb.length() > 0) {
                sb.append('|');
            }
            sb.append(p.start).append(',').append(p.end).append(',').append(p.enabled ? 1 : 0);
        }
        sp.edit().putString(K_QUIET, sb.toString()).apply();
    }

    /** 当前是否处于免打扰时段（此时自动报时会被跳过）。 */
    public boolean isQuietNow() {
        if (!isQuietEnabled()) {
            return false;
        }
        Calendar c = Calendar.getInstance();
        int now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        List<QuietPeriod> periods = getQuietPeriods();
        for (int i = 0; i < periods.size(); i++) {
            if (periods.get(i).contains(now)) {
                return true;
            }
        }
        return false;
    }
}

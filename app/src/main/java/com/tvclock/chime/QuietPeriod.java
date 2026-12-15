package com.tvclock.chime;

import java.util.Locale;

/** 一个免打扰（静默）时段，支持跨零点。 */
public class QuietPeriod {

    /** 开始时间：从 00:00 起的分钟数，0..1439。 */
    public int start;

    /** 结束时间：从 00:00 起的分钟数，0..1439。 */
    public int end;

    public boolean enabled;

    public QuietPeriod(int start, int end, boolean enabled) {
        this.start = start;
        this.end = end;
        this.enabled = enabled;
    }

    /** 该时段是否覆盖给定的分钟数。 */
    public boolean contains(int minuteOfDay) {
        if (!enabled || start == end) {
            return false;
        }
        if (start < end) {
            return minuteOfDay >= start && minuteOfDay < end;
        }
        // 跨零点，例如 22:00 - 08:00
        return minuteOfDay >= start || minuteOfDay < end;
    }

    public String format() {
        return String.format(Locale.CHINA, "%02d:%02d-%02d:%02d",
                start / 60, start % 60, end / 60, end % 60);
    }

    public static String formatMinute(int minuteOfDay) {
        int m = ((minuteOfDay % 1440) + 1440) % 1440;
        return String.format(Locale.CHINA, "%02d:%02d", m / 60, m % 60);
    }
}

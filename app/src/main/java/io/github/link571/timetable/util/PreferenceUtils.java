package io.github.link571.timetable.util;

import android.content.Context;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.data.database.AppDatabase;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

public class PreferenceUtils {

    private static final String PREFS_NAME = "timetable_prefs";
    private static final String KEY_REMINDER_ENABLED = "reminder_enabled";
    private static final String KEY_REMINDER_MINUTES = "reminder_minutes";
    private static final String KEY_THEME_COLOR = "theme_color";
    private static final String KEY_PERIOD_TIMES = "period_times";
    private static final String KEY_WEEK_MODE = "week_mode";
    private static final String KEY_MORNING_COUNT = "morning_count";
    private static final String KEY_AFTERNOON_COUNT = "afternoon_count";
    private static final String KEY_EVENING_COUNT = "evening_count";

    public static final int WEEK_MODE_NORMAL = 0;  // 周一至周五
    public static final int WEEK_MODE_WEEKEND = 1; // 周一至周日

    public static final int WEEK_MODE_SMART = 2;

    public static int displayedDays(int mode, int weekendCourses) {
        return mode == WEEK_MODE_WEEKEND || (mode == WEEK_MODE_SMART && weekendCourses > 0) ? 7 : 5;
    }

    // 默认节次时间（12节，作为初始值和回退值）
    public static final String[] DEFAULT_PERIOD_TIMES = {
        "08:00-08:45", "08:55-09:40", "09:50-10:35", "10:45-11:30",
        "11:40-12:25", "14:00-14:45", "14:55-15:40", "15:50-16:35",
        "16:45-17:30", "17:40-18:25", "19:00-19:45", "19:55-20:40"
    };

    // --- 节次数量管理 ---

    /** 上午课程节数，默认 5 */
    public static int getMorningCount(Context context) {
        Profile profile = active;
        if (profile != null) return profile.counts[0];
        return getPrefs(context).getInt(KEY_MORNING_COUNT, 5);
    }

    /** 下午课程节数，默认 5 */
    public static int getAfternoonCount(Context context) {
        Profile profile = active;
        if (profile != null) return profile.counts[1];
        return getPrefs(context).getInt(KEY_AFTERNOON_COUNT, 5);
    }

    /** 晚课节数，默认 2 */
    public static int getEveningCount(Context context) {
        Profile profile = active;
        if (profile != null) return profile.counts[2];
        return getPrefs(context).getInt(KEY_EVENING_COUNT, 2);
    }

    /** 总节次数 = 上午 + 下午 + 晚课 */
    public static int getTotalPeriodCount(Context context) {
        return getMorningCount(context) + getAfternoonCount(context) + getEveningCount(context);
    }

    /**
     * 根据节次编号返回所属时段
     * @param period 节次编号（从 1 开始）
     * @return "上午" / "下午" / "晚课"
     */
    public static String getPeriodSection(Context context, int period) {
        int morning = getMorningCount(context);
        int afternoon = getAfternoonCount(context);
        if (period <= morning) return "上午";
        if (period <= morning + afternoon) return "下午";
        return "晚课";
    }


    // --- 提醒设置 ---

    public static boolean isReminderEnabled(Context context) {
        return getPrefs(context).getBoolean(KEY_REMINDER_ENABLED, false);
    }

    public static void setReminderEnabled(Context context, boolean enabled) {
        getPrefs(context).edit().putBoolean(KEY_REMINDER_ENABLED, enabled).apply();
    }

    public static int getReminderMinutes(Context context) {
        return getPrefs(context).getInt(KEY_REMINDER_MINUTES, 15);
    }

    public static void setReminderMinutes(Context context, int minutes) {
        getPrefs(context).edit().putInt(KEY_REMINDER_MINUTES, minutes).apply();
    }

    // --- 主题颜色 ---

    public static final String MODE = "appearance_mode";
    public static final String BAR = "appearance_bar";
    public static final String GLASS = "appearance_glass";

    public static int appearance(Context context, String key) {
        return getPrefs(context).getInt(key, MODE.equals(key) ? 0 : 1);
    }

    public static void setAppearance(Context context, String key, int option) {
        getPrefs(context).edit().putInt(key, option).apply();
    }

    public static int getThemeColor(Context context) {
        return getPrefs(context).getInt(KEY_THEME_COLOR, 0xFF1565C0);
    }

    public static void setThemeColor(Context context, int color) {
        getPrefs(context).edit().putInt(KEY_THEME_COLOR, color).apply();
    }

    // --- 节次时间（动态长度） ---

    /**
     * 获取节次时间数组，长度 = 总节次数
     * 若未存储过，则返回默认 12 节时间
     */
    public static String[] getPeriodTimes(Context context) {
        Profile profile = active;
        return profile == null ? defaultTimes(context) : profile.times.clone();
    }

    private static String[] defaultTimes(Context context) {
        String json = getPrefs(context).getString(KEY_PERIOD_TIMES, null);
        if (json == null) return DEFAULT_PERIOD_TIMES.clone();
        try {
            JSONArray arr = new JSONArray(json);
            int len = arr.length();
            String[] times = new String[len];
            for (int i = 0; i < len; i++) {
                times[i] = arr.getString(i);
            }
            return times;
        } catch (JSONException e) {
            return DEFAULT_PERIOD_TIMES.clone();
        }
    }

    public static int[] getPeriodCounts(Context context) {
        Profile profile = active;
        return profile == null ? defaultCounts(context) : profile.counts.clone();
    }

    private static int[] defaultCounts(Context context) {
        SharedPreferences p = getPrefs(context);
        return new int[]{p.getInt(KEY_MORNING_COUNT,5), p.getInt(KEY_AFTERNOON_COUNT,5), p.getInt(KEY_EVENING_COUNT,2)};
    }

    // In-memory projection for synchronous UI readers. Room owns all saved semesters.
    private static volatile Profile active;

    private static final class Profile {
        final int id;
        final int[] counts;
        final String[] times;

        Profile(int id, String json) throws JSONException {
            this.id = id;
            JSONArray a = new JSONArray(json);
            counts = new int[]{a.getInt(0), a.getInt(1), a.getInt(2)};
            int n = counts[0] + counts[1] + counts[2];
            if (n < 1 || n > 30 || a.length() != n + 3) throw new JSONException("period count");
            times = new String[n];
            for (int i = 0; i < n; i++) times[i] = a.getString(i + 3);
        }
    }

    public static String legacyProfile(Context context, int id) {
        SharedPreferences prefs = getPrefs(context);
        String current = snapshot(defaultCounts(context), defaultTimes(context));
        return id == prefs.getInt("schedule_semester", 0) ? current
                : prefs.getString("schedule_profile_" + id, prefs.getString("schedule_profile_0", current));
    }

    private static Profile profile(Context context, Semester term) {
        String data = term.scheduleJson;
        if (data == null) data = snapshot(defaultCounts(context), defaultTimes(context));
        try {
            return new Profile(term.getId(), data);
        } catch (JSONException invalid) {
            throw new IllegalStateException("作息数据无效", invalid);
        }
    }

    public static String[] timesFor(Context context, Semester term) {
        return profile(context, term).times;
    }

    public static void cacheActive(Context context, Semester term) {
        active = term == null ? null : profile(context, term);
    }

    private static void putSchedule(SharedPreferences.Editor editor, int[] counts, String[] times) {
        JSONArray arr = new JSONArray();
        for (String t : times) arr.put(t);
        editor.putInt(KEY_MORNING_COUNT, counts[0]).putInt(KEY_AFTERNOON_COUNT, counts[1])
                .putInt(KEY_EVENING_COUNT, counts[2]).putString(KEY_PERIOD_TIMES, arr.toString());
    }

    public static String snapshot(int[] counts, String[] times) {
        JSONArray values = new JSONArray();
        for (int n : counts) values.put(n);
        for (String time : times) values.put(time);
        return values.toString();
    }

    public static int periodCountFor(Context context, int id) {
        if (id == 0) return getTotalPeriodCount(context);
        Semester term = AppDatabase.getInstance(context).semesterDao().getByIdSync(id);
        return timesFor(context, term).length;
    }

    public static int activeScheduleId() {
        Profile current = active;
        return current == null ? 0 : current.id;
    }

    public static void saveSchedule(Context context, int termId, int[] counts, String[] times) {
        if (termId == 0) {
            SharedPreferences.Editor editor = getPrefs(context).edit();
            putSchedule(editor, counts, times);
            editor.apply();
            return;
        }
        io.github.link571.timetable.repository.TimetableRepository.getInstance(context)
                .saveSchedule(termId, snapshot(counts, times));
    }

    // --- 显示模式 ---

    public static final String OFF_WEEK = "show_off_week";
    private static final String FONT = "font_family";
    private static final String SIZE = "font_percent";
    private static final String[] FAMILIES = {null, "serif", "monospace", "sans-serif-medium"};

    public static boolean showOffWeek(Context context) {
        return getPrefs(context).getBoolean(OFF_WEEK, false);
    }

    public static void setShowOffWeek(Context context, boolean show) {
        getPrefs(context).edit().putBoolean(OFF_WEEK, show).apply();
    }

    public static int fontIndex(Context context) {
        int index = getPrefs(context).getInt(FONT, 0);
        return index >= 0 && index < FAMILIES.length ? index : 0;
    }

    public static String fontFamily(int index) { return FAMILIES[index]; }

    public static int fontPercent(Context context) {
        return getPrefs(context).getInt(SIZE, 100);
    }

    public static void saveFont(Context context, int index, int percent) {
        getPrefs(context).edit().putInt(FONT, index).putInt(SIZE, percent).apply();
    }

    public static int getWeekMode(Context context) {
        return getPrefs(context).getInt(KEY_WEEK_MODE, WEEK_MODE_SMART);
    }

    public static void setWeekMode(Context context, int mode) {
        getPrefs(context).edit().putInt(KEY_WEEK_MODE, mode).apply();
    }

    // --- 时间解析工具 ---

    /** 从 "08:00-08:45" 格式解析开始小时 */
    public static int parsePeriodStartHour(String periodTime) {
        try { return Integer.parseInt(periodTime.substring(0, 2)); } catch (Exception e) { return 8; }
    }

    /** 从 "08:00-08:45" 格式解析开始分钟 */
    public static int parsePeriodStartMinute(String periodTime) {
        try { return Integer.parseInt(periodTime.substring(3, 5)); } catch (Exception e) { return 0; }
    }

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}

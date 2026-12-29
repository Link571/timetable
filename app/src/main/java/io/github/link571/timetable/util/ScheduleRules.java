package io.github.link571.timetable.util;

import io.github.link571.timetable.data.model.Course;
import java.util.Collections;
import java.util.List;

public final class ScheduleRules {
    public static final int LESSON_MINUTES = 45;
    public static final int BREAK_MINUTES = 10;
    private static final int DAY = 24 * 60;

    private ScheduleRules() {}

    private static String clock(int minutes) {
        return String.format(java.util.Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }

    public static int start(String range) {
        return minutes(range.split("-", -1)[0]);
    }

    public static int end(String range) {
        String[] pair = range.split("-", -1);
        return pair.length == 2 ? minutes(pair[1]) : -1;
    }

    /** Returns null when a full period would cross midnight. */
    public static String defaultPeriod(int start) {
        if (start < 0 || start >= DAY - LESSON_MINUTES) return null;
        return clock(start) + "-" + clock(start + LESSON_MINUTES);
    }

    public static String editPeriod(String current, boolean editStart, int selected) {
        if (editStart) return defaultPeriod(selected);
        int from = start(current);
        if (from < 0 || selected <= from || selected >= DAY) return null;
        return clock(from) + "-" + clock(selected);
    }

    public static boolean overlapsNext(String[] times, int index) {
        return index + 1 < times.length && end(times[index]) > start(times[index + 1]);
    }

    /** Exclusive end of the morning, afternoon or evening containing this zero-based index. */
    public static int sectionEnd(int[] counts, int index) {
        int limit = 0;
        for (int count : counts) {
            limit += count;
            if (index < limit) return limit;
        }
        throw new IndexOutOfBoundsException("Unknown period " + index);
    }

    /** Keep the next section's chosen start intact, even when it differs from the default. */
    public static String[] rescheduleAfter(String[] times, int index, int sectionEnd) {
        String[] proposal = times.clone();
        for (int i = index + 1; i < sectionEnd; i++) {
            proposal[i] = defaultPeriod(end(proposal[i - 1]) + BREAK_MINUTES);
            if (proposal[i] == null) return null;
        }
        return overlapsNext(proposal, sectionEnd - 1) ? null : proposal;
    }

    public static int minutes(String value) {
        if (value == null || !value.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) return -1;
        return Integer.parseInt(value.substring(0, 2)) * 60 + Integer.parseInt(value.substring(3));
    }

    /** Returns the first invalid period, or zero for an ordered timetable. */
    public static int invalidPeriod(String[] times) {
        int previousEnd = 0;
        for (int i = 0; i < times.length; i++) {
            String[] pair = times[i].split("-", -1);
            if (pair.length != 2) return i + 1;
            int start = minutes(pair[0]);
            int end = minutes(pair[1]);
            if (start < previousEnd || end <= start) return i + 1;
            previousEnd = end;
        }
        return 0;
    }

    public static final int MAX_DURATION = 4;

    public static boolean validDay(int day) {
        return day >= 1 && day <= 7;
    }

    public static boolean validSlot(int day, int start, int duration, int periods) {
        return validDay(day) && duration <= MAX_DURATION && validSpan(start, duration, periods);
    }

    public static boolean fits(Course c, int weeks, int periods) {
        return validSlot(c.getDayOfWeek(), c.getStartPeriod(), c.getDuration(), periods)
                && validWeeks(c.getWeekPattern(), weeks);
    }

    public static boolean visible(Course c, int week, int weeks, int periods, boolean showOffWeek) {
        if (week < 1 || week > weeks) return false;
        if (occurs(c, week, periods)) return true;
        if (!showOffWeek || c.getWeekPattern() == null
                || !validSlot(c.getDayOfWeek(), c.getStartPeriod(), c.getDuration(), periods)) return false;
        for (int w : c.getWeekPattern()) if (w >= 1 && w <= weeks) return true;
        return false;
    }

    public static int activeWeekendCount(List<Course> courses, int week, int periods) {
        int count = 0;
        for (Course c : courses) if (c.getDayOfWeek() > 5 && occurs(c, week, periods)) count++;
        return count;
    }

    public static int weekendCount(List<Course> courses) {
        int count = 0;
        for (Course c : courses) if (c.getDayOfWeek() > 5) count++;
        return count;
    }

    public static boolean validWeeks(List<Integer> pattern, int weeks) {
        if (pattern == null || pattern.isEmpty()) return false;
        for (int week : pattern) if (week < 1 || week > weeks) return false;
        return true;
    }

    public static boolean overlaps(Course a, Course b) {
        return a.getDayOfWeek() == b.getDayOfWeek()
                && a.getStartPeriod() < b.getStartPeriod() + b.getDuration()
                && b.getStartPeriod() < a.getStartPeriod() + a.getDuration()
                && !Collections.disjoint(a.getWeekPattern(), b.getWeekPattern());
    }

    public static boolean occurs(Course c, int week, int periods) {
        return week > 0 && validSlot(c.getDayOfWeek(), c.getStartPeriod(), c.getDuration(), periods)
                && WeekPatternUtils.isActiveInWeek(c.getWeekPattern(), week);
    }

    public static long occurrenceId(int civilDay, int courseId) {
        return ((long) civilDay << 32) | (courseId & 0xffffffffL);
    }

    public static boolean validSpan(int start, int duration, int count) {
        return start > 0 && duration > 0 && start <= count && duration <= count - start + 1;
    }
}

package com.example.timetable.util;

public final class ScheduleRules {
    private ScheduleRules() {}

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

    public static boolean validSpan(int start, int duration, int count) {
        return start > 0 && duration > 0 && start <= count && duration <= count - start + 1;
    }
}

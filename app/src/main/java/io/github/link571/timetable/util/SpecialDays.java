package io.github.link571.timetable.util;

import android.content.Context;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import java.util.*;

public final class SpecialDays {
    // Civil date keys avoid shifts when the device changes time zones.
    public static int key(Calendar c) {
        return c.get(Calendar.YEAR)*10000 + (c.get(Calendar.MONTH)+1)*100 + c.get(Calendar.DAY_OF_MONTH);
    }

    public static Map<String,Integer> rules(Semester term) {
        Map<String,Integer> result = new HashMap<>();
        if (term.specialDaysJson == null) return result;
        try {
            org.json.JSONObject data = new org.json.JSONObject(term.specialDaysJson);
            Iterator<String> keys = data.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                result.put(key, data.getInt(key));
            }
            return result;
        } catch (org.json.JSONException invalid) {
            throw new IllegalStateException("特殊日期数据无效", invalid);
        }
    }

    public static SpecialDays load(Context context, Semester term) {
        return new SpecialDays(term, rules(term));
    }

    public static String warning(long monday, int weeks, Map<String,Integer> rules) {
        int first = key(DateUtils.getDateForDay(monday, 1, 1));
        int last = key(DateUtils.getDateForDay(monday, weeks, 7));
        List<String> warnings = new ArrayList<>();
        for (Map.Entry<String,Integer> rule : rules.entrySet()) {
            String[] range = rule.getKey().split("-");
            int start = Integer.parseInt(range[0]), end = Integer.parseInt(range[1]);
            int from = rule.getValue();
            String target = date(start) + (start == end ? "" : " 至 " + date(end));
            if (from != 0 && (from < first || from > last))
                warnings.add(target + " 补课来源 " + date(from) + " 超出学期，补课不生效");
            else if (start < first || end > last)
                warnings.add(target + (from == 0 ? " 停课" : " 补课") + "，超出学期的日期不生效");
        }
        Collections.sort(warnings);
        return warnings.isEmpty() ? "" : "\n\n以下安排仍会保留，请核对特殊日期：\n" + warnings.stream().collect(java.util.stream.Collectors.joining("\n"));
    }

    private static String date(int key) {
        return String.format(Locale.ROOT, "%04d-%02d-%02d", key / 10000, key / 100 % 100, key % 100);
    }

    private final Map<Integer,Integer> source = new HashMap<>();

    public SpecialDays(Semester term, Map<String,?> rules) {
        if (rules.isEmpty()) return;
        Map<Integer,Integer> dates = new HashMap<>();
        Calendar c = DateUtils.getDateForDay(term.getStartDate(),1,1);
        for (int i=0; i<term.getTotalWeeks()*7; i++) {
            dates.put(key(c), i);
            c.add(Calendar.DATE,1);
        }
        for (Map.Entry<String,?> entry : rules.entrySet()) {
            String[] range = entry.getKey().split("-");
            int first = Integer.parseInt(range[0]), last = Integer.parseInt(range[1]);
            int from = (Integer)entry.getValue();
            Integer replacement = from == 0 ? Integer.valueOf(-1) : dates.get(from);
            if (replacement == null) continue;
            for (Map.Entry<Integer,Integer> date : dates.entrySet()) {
                if (date.getKey() >= first && date.getKey() <= last)
                    source.put(date.getValue(), replacement);
            }
        }
    }

    public String label(int week, int day) {
        Integer from = source.get((week-1)*7+day-1);
        return from == null ? "" : from < 0 ? "停课" : "补课";
    }

    // Read from the original teaching week even if the source day is itself cancelled.
    public List<Course> week(List<Course> all, int week) {
        if (source.isEmpty()) return all;
        boolean changed = false;
        for (int i=0; i<7; i++) changed |= source.containsKey((week-1)*7+i);
        if (!changed) return all;
        List<Course> result = new ArrayList<>();
        for (int day=1; day<=7; day++) {
            Integer from = source.get((week-1)*7+day-1);
            if (from != null && from < 0) continue;
            for (Course c : all) {
                if (from == null) {
                    if (c.getDayOfWeek() == day) result.add(c);
                } else if (c.getDayOfWeek() == from%7+1 && c.getWeekPattern().contains(from/7+1)) {
                    Course copy = c.copy();
                    copy.setDayOfWeek(day);
                    copy.setWeekPattern(Collections.singletonList(week));
                    result.add(copy);
                }
            }
        }
        return result;
    }
}

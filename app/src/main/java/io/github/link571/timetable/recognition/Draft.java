package io.github.link571.timetable.recognition;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.util.ScheduleRules;
import io.github.link571.timetable.util.WeekPatternUtils;
import java.util.*;
import java.util.regex.*;

final class Draft {
    String name = "", room = "", teacher = "", weeks = "", raw = "";
    int day, start, duration;
    int left, top, right, bottom;
    boolean selected = true, checked, uncertain;
    final Set<String> teacherOptions=new LinkedHashSet<>();

    static final Pattern WEEK = Pattern.compile(
            "第?\\d{1,2}(?:[-~至到—]\\d{1,2})?(?:[,，、]第?\\d{1,2}(?:[-~至到—]\\d{1,2})?)*" +
            "(?:[单双]?周(?:[(（]?[单双][)）]?周?)?|[(（][单双][)）])|[单双每全]周");
    private static final Pattern PERIOD = Pattern.compile("第?(\\d{1,2})(?:[-~至到、](\\d{1,2}))?节");
    static final Pattern ROOM = Pattern.compile("(?m).*(?:教学楼|教室|楼|机房|操场|田径场|体育馆|运动场|实验室|线上|会议|[A-Za-z]?[-栋区教]?\\d{3,4}[A-Za-z]?$).*");
    private static final Pattern RANGE = Pattern.compile("(\\d{1,2})(?:-(\\d{1,2}))?");

    static List<Integer> parseWeeks(String input, int total) {
        if (total < 1 || total > 52) return Collections.emptyList();
        String s = input.replaceAll("[\\s第()（）]", "").replaceAll("[～~至到—–]", "-")
                .replaceAll("[，、]", ",").replace("周", "");
        if (s.equals("全") || s.equals("每")) return WeekPatternUtils.generatePattern(total, "all", null);
        if (s.equals("单") || s.equals("双"))
            return WeekPatternUtils.generatePattern(total, s.equals("单") ? "odd" : "even", null);
        int parity = s.endsWith("单") ? 1 : s.endsWith("双") ? 0 : -1;
        if (parity != -1) s = s.substring(0, s.length() - 1);
        SortedSet<Integer> result = new TreeSet<>();
        for (String part : s.split(",", -1)) {
            Matcher m = RANGE.matcher(part);
            if (!m.matches()) return Collections.emptyList();
            int lo = Integer.parseInt(m.group(1)), hi = m.group(2) == null ? lo : Integer.parseInt(m.group(2));
            if (lo < 1 || hi > total || lo > hi) return Collections.emptyList();
            for (int i = lo; i <= hi; i++) if (parity < 0 || i % 2 == parity) result.add(i);
        }
        return new ArrayList<>(result);
    }

    void read(String source) {
        raw = source;
        String text = source.replaceAll("[ \\t]", "").replace('～','~').replace('–','-')
                .replaceAll("周[、,，](?=第?\\d+(?:[-~至]\\d+)?周)", ",");
        Matcher period = PERIOD.matcher(text);
        if (period.find()) {
            start = Integer.parseInt(period.group(1));
            duration = period.group(2) == null ? 1 : Integer.parseInt(period.group(2)) - start + 1;
            text = period.replaceAll("");
        }
        Matcher w = WEEK.matcher(text);
        if (w.find()) {
            weeks = w.group();
            if (w.find()) { weeks = ""; uncertain = true; }
            text = w.replaceAll("");
        }
        List<String> rest = new ArrayList<>();
        for (String line : text.split("[\\n/|;；@]+")) {
            String t = line.replaceAll("^[,，:：()（）\\[\\]【】·]+|[,，:：()（）\\[\\]【】·]+$", "");
            if (t.isEmpty()) continue;
            if (t.matches("^(任课教师|教师|老师)[:：].*|.*老师$"))
                teacher = t.replaceFirst("^(任课教师|教师|老师)[:：]", "").replaceFirst("老师$", "");
            else if (t.matches("^(地点|教室|上课地点)[:：].*") || ROOM.matcher(t).matches())
                room = t.replaceFirst("^(地点|教室|上课地点)[:：]", "");
            else rest.add(t.replaceFirst("^课程(名称)?[:：]", ""));
        }
        if (!rest.isEmpty()) name = rest.remove(0);
        if (!rest.isEmpty() && teacher.isEmpty() && rest.get(rest.size()-1).matches("[\\u4e00-\\u9fa5]{2,4}")) {
            teacher = rest.remove(rest.size()-1);
            uncertain = true;
        }
        for (String s : rest) { name += s; uncertain = true; }
    }

    String problem(int total, int periods) {
        if (name.trim().isEmpty()) return "缺少课程名称";
        if (room.trim().isEmpty()) return "请填写教室或上课地点";
        if (!ScheduleRules.validDay(day)) return "星期应为 1–7";
        if (duration > ScheduleRules.MAX_DURATION) return "连课超过 4 节，请拆分";
        if (!ScheduleRules.validSlot(day, start, duration, periods)) return "节次应在 1–" + periods + " 节内";
        if (weeks.isEmpty()) return "需要指定周次";
        if (!ScheduleRules.validWeeks(parseWeeks(weeks, total), total)) return "请检查周次（1–" + total + " 周）";
        return "";
    }

    Course course(int total) {
        Course c = new Course();
        c.setName(name.trim()); c.setTeacher(teacher.trim()); c.setClassroom(room.trim());
        c.setDayOfWeek(day); c.setStartPeriod(start); c.setDuration(duration);
        c.setWeekPattern(parseWeeks(weeks, total));
        return c;
    }
}

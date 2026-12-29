package io.github.link571.timetable.ui.timetable;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.util.ScheduleRules;
import java.util.List;

/** Uses actual teaching periods, including breaks inside a multi-period class. */
final class HomeSummary {
    private HomeSummary() {}

    static String describe(List<Course> today, List<Course> tomorrow, int week, int day,
                           String[] times, int[] counts, int minute) {
        int lessons = 0, next = times.length;
        Course upcoming = null;
        boolean started = false;
        for (Course c : today) {
            if (c.getDayOfWeek() != day || !ScheduleRules.occurs(c, week, times.length)) continue;
            lessons += c.getDuration();
            for (int i = c.getStartPeriod() - 1; i < c.getStartPeriod() - 1 + c.getDuration(); i++) {
                if (ScheduleRules.start(times[i]) > minute) {
                    if (i < next) {
                        next = i;
                        upcoming = c;
                    }
                    break;
                }
                started = true;
                int remaining = ScheduleRules.end(times[i]) - minute;
                if (remaining > 0) return "距离下课还有 " + remaining + " 分钟\n" + detail(c);
            }
        }
        if (upcoming != null) {
            String time = times[next].substring(0, 5);
            String headline;
            if (counts[0] > 0 && counts[1] > 0 && next < counts[0] + counts[1]
                    && minute >= ScheduleRules.end(times[counts[0] - 1])
                    && minute < ScheduleRules.start(times[counts[0]])) {
                headline = "午休中，下午 " + time + " 开始上课";
            } else if (!started) {
                headline = "今天共 " + lessons + " 节课，第一节 " + time + " 开始";
            } else {
                headline = "距离下一节课还有 " + (ScheduleRules.start(times[next]) - minute) + " 分钟";
            }
            return headline + "\n" + detail(upcoming);
        }
        if (minute >= 18 * 60) {
            int total = 0, first = times.length;
            for (Course c : tomorrow) {
                if (c.getDayOfWeek() != day % 7 + 1
                        || !ScheduleRules.occurs(c, day == 7 ? week + 1 : week, times.length)) continue;
                total += c.getDuration();
                first = Math.min(first, c.getStartPeriod() - 1);
            }
            if (total > 0) return (lessons == 0 ? "今天没有课程" : "今天的课程已结束")
                    + "\n明天有 " + total + " 节课，第一节 " + times[first].substring(0, 5) + " 开始";
        }
        return lessons == 0 ? "今天没有课程" : "今天的课程已结束";
    }

    private static String detail(Course c) {
        return c.getName() + "  ·  " + c.getClassroom();
    }
}

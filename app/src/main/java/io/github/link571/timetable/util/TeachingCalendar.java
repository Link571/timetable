package io.github.link571.timetable.util;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import java.io.IOException;
import java.util.Calendar;
import java.util.List;

/** Expand actual teaching dates before serialization. No storage or UI dependencies. */
public final class TeachingCalendar {
    private TeachingCalendar() {}

    public interface Visitor {
        void visit(Course course, int day, long start, long end) throws IOException;
    }

    public static long at(Calendar date, int minutes) {
        date.set(Calendar.HOUR_OF_DAY, minutes / 60);
        date.set(Calendar.MINUTE, minutes % 60);
        return date.getTimeInMillis();
    }

    public static int visit(Semester term, List<Course> rows, SpecialDays days, String[] times,
                            Visitor visitor) throws IOException {
        int count = 0;
        int[] starts = new int[times.length], ends = new int[times.length];
        for (int i=0; i<times.length; i++) {
            starts[i] = ScheduleRules.start(times[i]);
            ends[i] = ScheduleRules.end(times[i]);
        }
        for (int week=1; week<=term.getTotalWeeks(); week++) {
            for (Course c : days.week(rows, week)) {
                if (!ScheduleRules.occurs(c, week, times.length)) continue;
                int index = c.getStartPeriod()-1;
                int from = starts[index], to = ends[index+c.getDuration()-1];
                if (from < 0 || to <= from) throw new IllegalArgumentException("请先检查作息时间");
                Calendar date = DateUtils.getDateForDay(term.getStartDate(), week, c.getDayOfWeek());
                int day = SpecialDays.key(date);
                long start = at(date, from), end = at(date, to);
                if (end <= start) throw new IllegalArgumentException("请检查夏令时切换日的作息时间");
                visitor.visit(c, day, start, end);
                count++;
            }
        }
        return count;
    }
}

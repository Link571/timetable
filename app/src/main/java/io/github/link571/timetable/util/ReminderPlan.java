package io.github.link571.timetable.util;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import java.util.Calendar;
import java.util.List;
import java.util.function.ObjLongConsumer;

/** Class instants use the device time zone. Subtract the lead time after resolving the civil date. */
public final class ReminderPlan {
    private ReminderPlan() {}

    // Widget IDs stay date + row ID. A reminder receipt also identifies the actual lesson time.
    static java.util.Map<Long,String> receipts(Semester term, List<Course> rows, SpecialDays days,
                                               String[] times, long now) {
        java.util.Map<Long,String> valid = new java.util.HashMap<>();
        Calendar date = Calendar.getInstance();
        date.setTimeInMillis(now);
        for (int offset=0; offset<2; offset++, date.add(Calendar.DATE, 1)) {
            int week = DateUtils.weekAt(term.getStartDate(), date.getTimeInMillis());
            if (week < 1 || week > term.getTotalWeeks()) continue;
            int day = (date.get(Calendar.DAY_OF_WEEK)+5)%7+1;
            Calendar lesson = DateUtils.getDateForDay(term.getStartDate(), week, day);
            for (Course c : days.week(rows, week)) {
                if (c.getDayOfWeek()!=day || !ScheduleRules.occurs(c,week,times.length)) continue;
                int minutes = ScheduleRules.start(times[c.getStartPeriod()-1]);
                if (minutes < 0) continue;
                long key = ScheduleRules.occurrenceId(SpecialDays.key(date), c.getId());
                long start = TeachingCalendar.at(lesson, minutes);
                valid.put(key, key + ":" + start + ":" + c.getStartPeriod() + ":"
                        + java.util.Objects.hash(c.getName(), c.getClassroom()));
            }
        }
        return valid;
    }

    public static long next(Semester semester, List<Course> courses, SpecialDays days,
                            String[] times, int leadMinutes, long now, long firedAt,
                            ObjLongConsumer<Course> notify) {
        return next(semester, courses, days, times, leadMinutes, now, firedAt, key -> false, notify);
    }

    public static long next(Semester semester, List<Course> courses, SpecialDays days,
                            String[] times, int leadMinutes, long now, long firedAt,
                            java.util.function.LongPredicate sent, ObjLongConsumer<Course> notify) {
        // Zero denotes a settings/startup rebuild. Never deliver a notification on that path.
        boolean delivery = firedAt > 0 && firedAt <= now;
        int[] starts = new int[times.length];
        for (int i = 0; i < times.length; i++) starts[i] = ScheduleRules.start(times[i]);
        long next = Long.MAX_VALUE;
        long monday = semester.getStartDate();
        int first = Math.max(1, DateUtils.weekAt(monday, now));
        for (int week = first; week <= semester.getTotalWeeks(); week++) {
            Calendar[] dates = new Calendar[8];
            for (Course course : days.week(courses, week)) {
                if (!ScheduleRules.occurs(course, week, times.length)) continue;
                int minutes = starts[course.getStartPeriod() - 1];
                if (minutes < 0) continue;
                int day = course.getDayOfWeek();
                if (dates[day] == null) dates[day] = DateUtils.getDateForDay(monday, week, day);
                Calendar date = dates[day];
                long start = TeachingCalendar.at(date, minutes);
                long trigger = start - leadMinutes * 60000L;
                if (start <= now) continue;
                long key = ScheduleRules.occurrenceId(SpecialDays.key(date), course.getId());
                if (sent.test(key)) continue;
                if (trigger > now) next = Math.min(next, trigger);
                else if (delivery) notify.accept(course, key);
            }
            if (next != Long.MAX_VALUE) return next;
        }
        return 0;
    }
}

package io.github.link571.timetable;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.repository.ArchiveReview;
import io.github.link571.timetable.util.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScheduleSafetyTest {
    private Course slot(int id, int start, int duration, Integer... weeks) {
        Course c = new Course();
        c.setName("数学");
        c.setClassroom("A" + id);
        c.setDayOfWeek(1);
        c.setId(id);
        c.setStartPeriod(start);
        c.setDuration(duration);
        c.setWeekPattern(Arrays.asList(weeks));
        return c;
    }

    @Test public void partialWeeksAndCrossingFinalPeriodRemainIntact() {
        Course c = slot(42, 12, 2, 1, 18, 19);
        var rows = Collections.singletonList(c);
        var review = ArchiveReview.check(rows, 18, 12);
        assertTrue(review.hasOutsidePeriods);
        assertEquals(19, review.requiredWeeks);
        assertEquals(Collections.singletonList(19), review.issues.get(0).outside);
        assertFalse(ScheduleRules.occurs(c, 1, 12));
        assertTrue(ScheduleRules.occurs(c, 18, 13));
        assertTrue(ArchiveReview.check(rows, 19, 13).issues.isEmpty());
        assertEquals(Arrays.asList(1,18,19), c.getWeekPattern());
    }

    @Test public void alternatingWeeksAndConflicts() {
        Course odd = slot(1, 1, 2, 1,3,5);
        Course even = slot(2, 2, 2, 2,4,6);
        assertTrue(ArchiveReview.check(Arrays.asList(odd,even), 18, 12).issues.isEmpty());
        assertEquals(2, ArchiveReview.check(Arrays.asList(odd, even, slot(3,2,1,3)),18,12).issues.size());
    }

    @Test public void civilDatesSurviveDstAndNewYear() {
        TimeZone original = TimeZone.getDefault();
        try {
            for (String zone : Arrays.asList("Asia/Shanghai","UTC","America/Los_Angeles")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone));
                long monday = DateUtils.inferMonday(1788739200000L);
                assertEquals("2026-09-07", DateUtils.civilDate(monday));
                for (String first : Arrays.asList("2026-09-07","2026-03-02")) {
                    long start = DateUtils.parseMonday(first);
                    for (int w : new int[]{1,2,18}) {
                        long actual = DateUtils.getDateForDay(start,w,1).getTimeInMillis();
                        String expected = java.time.LocalDate.parse(first).plusWeeks(w-1).toString();
                        assertEquals(expected, DateUtils.civilDate(actual));
                        assertEquals(w, DateUtils.weekAt(start, actual));
                        assertEquals(w, DateUtils.weekAt(start, DateUtils.getDateForDay(start,w+1,1).getTimeInMillis()-1));
                    }
                }
            }
        } finally { TimeZone.setDefault(original); }
    }

    @Test public void delayedAlarmCatchesPendingClassesOnlyOnce() {
        Semester term = new Semester();
        term.setStartDate(DateUtils.parseMonday("2026-09-07"));
        term.setTotalWeeks(1);
        List<Course> rows = Arrays.asList(slot(1,1,1,1),slot(2,2,1,1),slot(3,2,1,1),slot(4,3,1,1));
        String[] times = {"08:00-08:45","08:55-09:40","09:50-10:35"};
        long base = term.getStartDate(), first = base + 465 * 60000L;
        long late = base + 522 * 60000L, third = base + 575 * 60000L;
        SpecialDays rules = new SpecialDays(term, Collections.emptyMap());
        Set<Long> sent = new HashSet<>();
        assertEquals(first,ReminderPlan.next(term,rows,rules,times,15,first-1,first,(c,k)->fail()));
        assertEquals(third,ReminderPlan.next(term,rows,rules,times,15,late,0,(c,k)->fail()));
        assertEquals(third,ReminderPlan.next(term,rows,rules,times,15,late,first,sent::contains,
                (c,k)->assertTrue(sent.add(k))));
        assertEquals(new HashSet<>(Arrays.asList(ScheduleRules.occurrenceId(20260907,2),
                ScheduleRules.occurrenceId(20260907,3))),sent);
        assertEquals(third,ReminderPlan.next(term,rows,rules,times,15,late,first,sent::contains,(c,k)->fail()));
        SpecialDays cancelled = new SpecialDays(term,Collections.singletonMap("20260907-20260907",0));
        assertEquals(0,ReminderPlan.next(term,rows,cancelled,times,15,late,first,(c,k)->fail()));
    }

    @Test public void simultaneousRemindersAtPreviousDayAndMakeup() {
        Semester s = new Semester();
        s.setStartDate(DateUtils.parseMonday("2026-09-07"));
        s.setTotalWeeks(2);
        List<Course> rows = Arrays.asList(slot(42,1,1,1), slot(43,1,1,1));
        SpecialDays rules = new SpecialDays(s, Collections.singletonMap("20260912-20260912",20260907));
        Set<Long> ids = new HashSet<>();
        String[] times = {"00:05-00:50"};
        long trigger = s.getStartDate() - 10 * 60000L;
        assertEquals(trigger, ReminderPlan.next(s,rows,rules,times,15,trigger-1,0,(c,key)->fail()));
        long makeup = ReminderPlan.next(s,rows,rules,times,15,trigger,trigger,(c,key)->ids.add(key));
        assertEquals(2,ids.size());
        assertEquals(0, ReminderPlan.next(s,rows,rules,times,15,makeup,makeup,(c,key)->ids.add(key)));
        assertEquals(4,ids.size());
        assertEquals(42, rows.get(0).getId());
    }
}

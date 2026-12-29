package io.github.link571.timetable.ui.timetable;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.util.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class HomeSummaryTest {
    private Course lesson(int day, int start, int duration, int week) {
        Course c = new Course();
        c.setName("数据结构");
        c.setClassroom("A201");
        c.setDayOfWeek(day);
        c.setStartPeriod(start);
        c.setDuration(duration);
        c.setWeekPattern(Collections.singletonList(week));
        return c;
    }

    private String at(List<Course> courses, int day, int minute) {
        return HomeSummary.describe(courses, courses, 1, day, PreferenceUtils.DEFAULT_PERIOD_TIMES,
                new int[]{5,5,2}, minute);
    }

    @Test public void countdownFollowsIndividualPeriodsAndBreaks() {
        List<Course> courses = Arrays.asList(lesson(1,6,2,1), lesson(1,1,2,1), lesson(1,12,2,1));
        assertTrue(at(courses,1,420).contains("今天共 4 节课，第一节 08:00"));
        assertTrue(at(courses,1,502).contains("还有 23 分钟"));
        assertTrue(at(courses,1,502).contains("数据结构"));
        assertTrue(at(courses,1,527).contains("下一节课还有 8 分钟"));
        assertTrue(at(courses,1,780).contains("下午 14:00"));
        assertTrue(at(courses,1,840).contains("下课还有 45 分钟"));
        assertEquals("今天没有课程",at(courses,6,840));
    }

    @Test public void sundayLooksIntoNextWeekAndEveningClassesTakePriority() {
        List<Course> courses = Arrays.asList(lesson(1,1,1,1), lesson(1,3,3,2), lesson(7,11,1,1));
        assertTrue(at(courses,7,19*60).contains("下课还有"));
        assertTrue(at(courses,7,20*60).contains("明天有 3 节课，第一节 09:50"));
    }

    @Test public void smartModeUsesActualWeekendIncludingCrossWeekMakeup() {
        Semester term = new Semester();
        term.setStartDate(DateUtils.parseMonday("2026-09-07"));
        term.setTotalWeeks(4);
        Map<String,Integer> rules = new HashMap<>();
        rules.put("20260912-20260912-停课",0);
        rules.put("20260919-20260919-补课",20260907);
        SpecialDays days = new SpecialDays(term,rules);
        List<Course> courses = Arrays.asList(lesson(1,1,1,1),lesson(6,1,1,1),lesson(7,12,2,3));
        for (int week = 1; week <= 3; week++) {
            int count = ScheduleRules.activeWeekendCount(days.week(courses,week),week,12);
            assertEquals(week == 2 ? 7 : 5, PreferenceUtils.displayedDays(PreferenceUtils.WEEK_MODE_SMART,count));
            assertEquals(5, PreferenceUtils.displayedDays(PreferenceUtils.WEEK_MODE_NORMAL,count));
            assertEquals(7, PreferenceUtils.displayedDays(PreferenceUtils.WEEK_MODE_WEEKEND,count));
        }
        assertFalse(ScheduleRules.occurs(lesson(8,1,1,1),1,12));
        assertFalse(ScheduleRules.occurs(lesson(6,1,5,1),1,12));
    }
}

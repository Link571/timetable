package io.github.link571.timetable;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.util.DateUtils;
import io.github.link571.timetable.util.ScheduleRules;
import io.github.link571.timetable.util.WeekPatternUtils;
import org.junit.Test;
import static org.junit.Assert.*;

public class ExampleUnitTest {
    @Test public void weekBoundaries() {
        assertEquals(99, DateUtils.weekAt(86400000L, 0));
        assertEquals(1, DateUtils.weekAt(0, 6 * 86400000L));
        assertEquals(2, DateUtils.weekAt(0, 7 * 86400000L));
    }
    @Test public void invalidTimes() {
        assertEquals(-1, ScheduleRules.minutes("24:00"));
        assertEquals(1, ScheduleRules.invalidPeriod(new String[]{"10:00-09:30"}));
        assertEquals(2, ScheduleRules.invalidPeriod(new String[]{"08:00-09:00","08:59-09:20"}));
        assertEquals(0, ScheduleRules.invalidPeriod(new String[]{"08:00-09:00","09:00-09:20"}));
    }
    @Test public void lastPeriod() {
        assertFalse(ScheduleRules.validSpan(12, 2, 12));
        assertTrue(ScheduleRules.validSpan(11, 2, 12));
    }
    @Test public void offWeekCoursesNeverDisplaceAnActiveCourse() {
        Course odd = new Course();
        odd.setWeekPattern(java.util.Arrays.asList(1, 3));
        Course even = new Course();
        even.setWeekPattern(java.util.Arrays.asList(2, 4));
        java.util.List<Course> slot = new java.util.ArrayList<>();
        WeekPatternUtils.addToSlot(slot, odd, 2, false);
        assertTrue(slot.isEmpty());
        WeekPatternUtils.addToSlot(slot, odd, 2, true);
        assertEquals(java.util.Collections.singletonList(odd), slot);
        WeekPatternUtils.addToSlot(slot, even, 2, true);
        WeekPatternUtils.addToSlot(slot, odd, 2, true);
        assertEquals(java.util.Collections.singletonList(even), slot);
        WeekPatternUtils.addToSlot(slot, even, 2, true);
        assertEquals(2, slot.size());
    }

    @Test public void alternatingWeeks() {
        assertEquals(java.util.Arrays.asList(1,3,5), WeekPatternUtils.generatePattern(5,"odd",null));
        assertEquals(java.util.Arrays.asList(2,4), WeekPatternUtils.generatePattern(5,"even",null));
    }
}

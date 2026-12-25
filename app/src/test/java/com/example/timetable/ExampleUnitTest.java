package com.example.timetable;

import com.example.timetable.util.DateUtils;
import com.example.timetable.util.ScheduleRules;
import com.example.timetable.util.WeekPatternUtils;
import org.junit.Test;
import static org.junit.Assert.*;

public class ExampleUnitTest {
    @Test public void weekBoundaries() {
        assertEquals(0, DateUtils.weekAt(86400000L, 0));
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
    @Test public void alternatingWeeks() {
        assertEquals(java.util.Arrays.asList(1,3,5), WeekPatternUtils.generatePattern(5,"odd",null));
        assertEquals(java.util.Arrays.asList(2,4), WeekPatternUtils.generatePattern(5,"even",null));
    }
}

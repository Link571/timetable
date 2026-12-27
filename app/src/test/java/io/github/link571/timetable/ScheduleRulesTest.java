package io.github.link571.timetable;

import io.github.link571.timetable.util.PreferenceUtils;
import io.github.link571.timetable.util.ScheduleRules;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScheduleRulesTest {
    @Test public void defaultDurationAndManualEnd() {
        String first = ScheduleRules.editPeriod("08:00-08:45", true, 8 * 60 + 20);
        assertEquals("08:20-09:05", first);
        assertEquals("08:20-09:30", ScheduleRules.editPeriod(first, false, 570));
        assertNull(ScheduleRules.editPeriod(first, false, 500));
        assertNull(ScheduleRules.defaultPeriod(23 * 60 + 15));
    }

    @Test public void morningCorrectionPreservesBothBreaksAndDraft() {
        String[] draft = PreferenceUtils.DEFAULT_PERIOD_TIMES.clone();
        draft[0] = "08:20-09:05";
        assertTrue(ScheduleRules.overlapsNext(draft, 0));
        String[] result = ScheduleRules.rescheduleAfter(draft, 0, ScheduleRules.sectionEnd(new int[]{5, 5, 2}, 0));
        assertEquals("09:15-10:00", result[1]);
        assertEquals("12:00-12:45", result[4]);
        assertEquals("14:00-14:45", result[5]);
        assertEquals("19:00-19:45", result[10]);
        assertEquals(0, ScheduleRules.invalidPeriod(result));
        assertEquals("08:55-09:40", draft[1]);
    }

    @Test public void customSectionStartsSurviveChangesInOtherSections() {
        int[] counts = {2, 2, 1};
        String[] draft = {"08:00-09:10", "08:55-09:40", "14:20-15:05", "14:55-15:40", "19:30-20:15"};
        String[] morning = ScheduleRules.rescheduleAfter(draft, 0, ScheduleRules.sectionEnd(counts, 0));
        assertEquals("14:20-15:05", morning[2]);
        assertEquals("14:55-15:40", morning[3]);
        String[] afternoon = ScheduleRules.rescheduleAfter(morning, 2, ScheduleRules.sectionEnd(counts, 2));
        assertArrayEquals(new String[]{"08:00-09:10", "09:20-10:05", "14:20-15:05",
                "15:15-16:00", "19:30-20:15"}, afternoon);
    }

    @Test public void correctionCannotPushIntoNextSection() {
        int[] counts = {2, 1, 1};
        String[] draft = {"12:30-13:15", "12:40-13:25", "14:00-14:45", "19:00-19:45"};
        assertNull(ScheduleRules.rescheduleAfter(draft, 0, ScheduleRules.sectionEnd(counts, 0)));
        assertEquals("12:40-13:25", draft[1]);
        assertEquals("14:00-14:45", draft[2]);
        draft[2] = "14:00-19:05";
        assertNull(ScheduleRules.rescheduleAfter(draft, 2, ScheduleRules.sectionEnd(counts, 2)));
        assertEquals("19:00-19:45", draft[3]);
    }

    @Test public void eveningCanStillBeRescheduled() {
        String[] draft = {"08:00-08:45", "14:00-14:45", "19:30-20:15", "19:55-20:40"};
        String[] result = ScheduleRules.rescheduleAfter(draft, 2, ScheduleRules.sectionEnd(new int[]{1, 1, 2}, 2));
        assertEquals("20:25-21:10", result[3]);
    }

    @Test public void noConflictAtBoundaryOrLastPeriod() {
        String[] times = {"08:00-08:55", "08:55-09:40"};
        assertFalse(ScheduleRules.overlapsNext(times, 0));
        assertFalse(ScheduleRules.overlapsNext(times, 1));
    }

    @Test public void overflowDoesNotPartiallyShiftDay() {
        String[] draft = {"21:10-22:30", "22:00-22:45", "23:00-23:45"};
        assertNull(ScheduleRules.rescheduleAfter(draft, 0, draft.length));
        assertEquals("22:00-22:45", draft[1]);
        assertEquals("23:00-23:45", draft[2]);
    }
}

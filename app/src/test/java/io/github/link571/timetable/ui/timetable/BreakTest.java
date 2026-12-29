package io.github.link571.timetable.ui.timetable;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.util.PreferenceUtils;
import org.junit.Test;
import static org.junit.Assert.*;

public class BreakTest {
    private boolean live(int first, int minute) {
        Course course = new Course();
        course.setStartPeriod(first);
        course.setDuration(2);
        return TimetableViewModel.inProgress(course, PreferenceUtils.DEFAULT_PERIOD_TIMES, minute, new int[]{5,5,2});
    }

    @Test public void lunchAndEveningBreaksAreNotTeachingTime() {
        assertTrue(live(5, 12*60+24));
        assertFalse(live(5, 12*60+25));
        assertFalse(live(5, 13*60));
        assertTrue(live(5, 14*60));
        assertFalse(live(5, 14*60+45));
        assertFalse(live(10, 18*60+30));
        assertTrue(live(1, 8*60+50));
    }
}

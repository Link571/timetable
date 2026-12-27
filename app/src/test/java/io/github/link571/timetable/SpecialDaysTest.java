package io.github.link571.timetable;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.util.SpecialDays;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class SpecialDaysTest {
    @Test public void holidayAndCrossWeekMakeupDoNotMutateOriginalCourses() {
        Semester term = new Semester();
        term.setStartDate(new GregorianCalendar(2026,Calendar.SEPTEMBER,7).getTimeInMillis());
        term.setTotalWeeks(4);
        Course monday = new Course();
        monday.setDayOfWeek(1);
        monday.setWeekPattern(Arrays.asList(1,3));
        monday.setName("Math");
        Course saturday = monday.copy();
        saturday.setName("Music");
        saturday.setDayOfWeek(6);
        List<Course> all = Arrays.asList(monday,saturday);
        Map<String,Integer> rules = new HashMap<>();
        rules.put("20260907-20260912-Holiday",0);
        rules.put("20260919-20260919-Makeup",20260907);
        SpecialDays days = new SpecialDays(term,rules);
        assertTrue(days.week(all,1).isEmpty());
        List<Course> second = days.week(all,2);
        assertEquals(2,second.size());
        Course replacement = second.get(1);
        assertEquals("Math",replacement.getName());
        assertEquals(6,replacement.getDayOfWeek());
        assertEquals(Collections.singletonList(2),replacement.getWeekPattern());
        assertEquals(1,monday.getDayOfWeek());
        assertEquals(Arrays.asList(1,3),monday.getWeekPattern());
        assertEquals(all,new SpecialDays(term,Collections.emptyMap()).week(all,1));
    }
}

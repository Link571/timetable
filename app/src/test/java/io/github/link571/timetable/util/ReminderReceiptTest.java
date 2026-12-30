package io.github.link571.timetable.util;

import io.github.link571.timetable.data.model.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReminderReceiptTest {
    @Test public void movedClassRemindsAgainWithSameWidgetId() {
        Semester term=new Semester();
        term.setStartDate(DateUtils.parseMonday("2026-09-07")); term.setTotalWeeks(1);
        SpecialDays days=new SpecialDays(term,Collections.emptyMap());
        Course c=new Course(); c.setId(42); c.setDayOfWeek(1); c.setStartPeriod(1);
        c.setWeekPattern(Collections.singletonList(1));
        long now=term.getStartDate()+470*60000L;
        List<Course> rows=Collections.singletonList(c);
        String[] times={"08:00-08:45","14:00-14:45"};
        Set<String> sent=new HashSet<>(ReminderPlan.receipts(term,rows,days,times,now).values());
        c.setStartPeriod(2);
        Map<Long,String> moved=ReminderPlan.receipts(term,rows,days,times,now);
        assertTrue(moved.containsKey(ScheduleRules.occurrenceId(20260907,42)));
        assertEquals(term.getStartDate()+825*60000L,ReminderPlan.next(term,rows,days,times,15,now,0,
                key->sent.contains(moved.get(key)),(row,key)->fail()));
        assertNotEquals(moved,ReminderPlan.receipts(term,rows,days,new String[]{times[0],"15:00-15:45"},now));
    }
}

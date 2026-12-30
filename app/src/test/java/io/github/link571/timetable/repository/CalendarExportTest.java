package io.github.link571.timetable.repository;

import io.github.link571.timetable.data.model.*;
import io.github.link571.timetable.util.*;
import java.io.StringWriter;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CalendarExportTest {
    @Test public void actualDaysStableUidAndEscaping() throws Exception {
        TimeZone saved=TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
            Semester term=new Semester();
            term.setId(7); term.setTotalWeeks(2); term.setStartDate(DateUtils.parseMonday("2026-09-07"));
            Course c=new Course();
            c.setId(42); c.setName("高数,一;二\\三\n下行"); c.setClassroom("教学楼".repeat(25));
            c.setNotes("private"); c.setTeacher("private");
            c.setDayOfWeek(1); c.setStartPeriod(1); c.setDuration(2); c.setWeekPattern(Collections.singletonList(1));
            Course even=c.copy(); even.setId(43); even.setWeekPattern(Collections.singletonList(2));
            Map<String,Integer> rules=new HashMap<>();
            rules.put("20260914-20260914-放假",0);
            rules.put("20260920-20260920-补课",20260907);
            assertTrue(SpecialDays.warning(term.getStartDate(),2,rules).isEmpty());
            assertTrue(SpecialDays.warning(DateUtils.parseMonday("2026-09-14"),2,rules).contains("2026-09-07"));
            for(int run=1;run<=2;run++) {
                StringWriter out=new StringWriter();
                assertEquals(2,CalendarExport.write(out,term,Arrays.asList(c,even),new SpecialDays(term,rules),
                        new String[]{"08:00-08:45","08:55-09:40"},run*1000));
                String text=out.toString();
                assertTrue(text.contains("UID:7-42-20260920@"));
                assertTrue(text.contains("UID:7-42-20260907@"));
                assertTrue(text.contains("DTSTART:20260920T000000Z"));
                assertTrue(text.contains("DTEND:20260920T014000Z"));
                assertTrue(text.contains("高数\\,一\\;二\\\\三\\n下行"));
                assertFalse(text.contains("private"));
                assertTrue(text.replace("\r\n ","").contains(c.getClassroom()));
                for(String line:text.split("\r\n")) assertTrue(line.getBytes("UTF-8").length<=75);
            }
        } finally {TimeZone.setDefault(saved);}
    }
}

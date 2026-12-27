package io.github.link571.timetable.ui.course;

import io.github.link571.timetable.data.model.Course;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class CourseGroupTest {
    private Course slot(int term, String teacher, int day, String room) {
        Course c = new Course();
        c.setSemesterId(term);
        c.setName("交通运输安全工程");
        c.setTeacher(teacher);
        c.setDayOfWeek(day);
        c.setClassroom(room);
        return c;
    }

    @Test public void searchKeepsAllTimesInWeekdayOrder() {
        Course a = slot(1,"刘老师",3,"E-204");
        Course b = slot(1,"刘老师 ",1,"E-101");
        List<Course> all = Arrays.asList(a,b);
        for (String query : Arrays.asList("", "刘老师", "周三", "e-204", "安全工程")) {
            List<CourseGroup> result = CourseGroup.filter(all,query);
            assertEquals(1,result.size());
            assertEquals(Arrays.asList(b,a),result.get(0).slots);
        }
        assertTrue(CourseGroup.filter(all,"周五").isEmpty());
    }

    @Test public void separateTermsAndTeachersAndHandleMissingTeacher() {
        List<Course> all = Arrays.asList(slot(1,null,1,"A"),slot(1,"",2,"B"),
                slot(1,"刘老师",3,"C"),slot(1,"张老师",4,"D"),slot(2,"张老师",5,"E"));
        assertEquals(4,CourseGroup.filter(all,"").size());
    }
}

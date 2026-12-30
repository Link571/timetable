package io.github.link571.timetable.ui.course;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.util.WeekPatternUtils;

import java.util.ArrayList;
import io.github.link571.timetable.util.ColorUtils;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A presentation group only. Each timetable slot retains its own database ID. */
final class CourseGroup {
    final String name;
    final String teacher;
    final int semester;
    final List<Course> slots = new ArrayList<>();

    private CourseGroup(Course course) {
        name = course.getName().trim();
        teacher = teacherOf(course);
        semester = course.getSemesterId();
    }

    private static String teacherOf(Course c) {
        return c.getTeacher() == null ? "" : c.getTeacher().trim();
    }

    boolean sameSubject(CourseGroup other) {
        return semester == other.semester && name.equals(other.name) && teacher.equals(other.teacher);
    }

    private boolean matches(String query) {
        if (query.isEmpty()) return true;
        for (Course c : slots) {
            String fields = name + " " + c.getClassroom() + " " + teacher + " "
                    + WeekPatternUtils.getDayName(c.getDayOfWeek());
            if (fields.toLowerCase(Locale.ROOT).contains(query)) return true;
        }
        return false;
    }

    static List<CourseGroup> filter(List<Course> courses, String search) {
        return search(group(courses), search);
    }

    static List<CourseGroup> search(List<CourseGroup> groups, String search) {
        String query = search.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return groups;
        List<CourseGroup> result = new ArrayList<>();
        for (CourseGroup group : groups) {
            if (group.matches(query)) result.add(group);
        }
        return result;
    }

    static List<CourseGroup> group(List<Course> courses) {
        Map<List<String>, CourseGroup> groups = new LinkedHashMap<>();
        for (Course course : courses) {
            List<String> key = new ArrayList<>(ColorUtils.subjectKey(course.getName(),course.getTeacher()));
            key.add(String.valueOf(course.getSemesterId()));
            groups.computeIfAbsent(key, ignored -> new CourseGroup(course)).slots.add(course);
        }
        List<CourseGroup> result = new ArrayList<>();
        for (CourseGroup group : groups.values()) {
            group.slots.sort(Comparator.comparingInt(Course::getDayOfWeek)
                    .thenComparingInt(Course::getStartPeriod).thenComparingInt(Course::getId));
            result.add(group);
        }
        return result;
    }
}

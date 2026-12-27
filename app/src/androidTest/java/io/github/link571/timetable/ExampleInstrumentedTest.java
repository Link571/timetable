package io.github.link571.timetable;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

/**
 * Instrumented test, which will execute on an Android device.
 *
 * @see <a href="http://d.android.com/tools/testing">Testing documentation</a>
 */
@RunWith(AndroidJUnit4.class)
public class ExampleInstrumentedTest {
    @Test
    public void useAppContext() {
        // Context of the app under test.
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(BuildConfig.APPLICATION_ID, appContext.getPackageName());
    }
    @Test public void roomPreservesCustomWeeks() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        io.github.link571.timetable.data.database.AppDatabase db = androidx.room.Room.inMemoryDatabaseBuilder(
                context, io.github.link571.timetable.data.database.AppDatabase.class).build();
        try {
            io.github.link571.timetable.data.model.Semester term = new io.github.link571.timetable.data.model.Semester();
            term.setName("Test");
            term.setActive(true);
            term.setTotalWeeks(16);
            int id = (int) db.semesterDao().insert(term);
            io.github.link571.timetable.data.model.Course course = new io.github.link571.timetable.data.model.Course();
            course.setName("Math");
            course.setClassroom("A203");
            course.setSemesterId(id);
            course.setWeekPattern(java.util.Arrays.asList(1,3,5));
            int courseId = (int) db.courseDao().insert(course);
            assertEquals(course.getWeekPattern(), db.courseDao().getCourseByIdSync(courseId).getWeekPattern());
            db.semesterDao().deleteById(id);
            assertNull(db.courseDao().getCourseByIdSync(courseId));
        } finally {
            db.close();
        }
    }
    @Test public void threeWidgetPeriodsFilterActualTeachingWeek() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        var db = io.github.link571.timetable.data.database.AppDatabase.getInstance(context);
        org.junit.Assume.assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        var term = new io.github.link571.timetable.data.model.Semester();
        term.setName("Widget test");
        term.setTotalWeeks(2);
        term.setStartDate(io.github.link571.timetable.util.DateUtils.getNearestMonday(System.currentTimeMillis()));
        term.setActive(true);
        int id = (int) db.semesterDao().insert(term);
        try {
            int today = (java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7 + 1;
            for (int day = 1; day <= 7; day++) {
                var course = new io.github.link571.timetable.data.model.Course();
                course.setSemesterId(id);
                course.setName("Day " + day);
                course.setClassroom("Room");
                course.setStartPeriod(1);
                course.setDayOfWeek(day);
                course.setWeekPattern(java.util.Collections.singletonList(1));
                db.courseDao().insert(course);
            }
            for (var period : io.github.link571.timetable.ui.widget.TimetableWidgetProvider.Period.values()) {
                var factory = new io.github.link571.timetable.ui.widget.WidgetRemoteViewsFactory(context,
                        new android.content.Intent().putExtra("period", period.name()));
                factory.onDataSetChanged();
                int expected = period.name().equals("WEEK") ? 7
                        : period.name().equals("TOMORROW") && today == 7 ? 0 : 1;
                assertEquals(expected, factory.getCount());
                if (expected > 0) {
                    var row = factory.getViewAt(0);
                    InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                        android.widget.TextView title = row.apply(context, new android.widget.FrameLayout(context))
                                .findViewById(R.id.tv_course_name);
                        assertEquals("Day " + (expected == 7 ? 1 : period.name().equals("TODAY") ? today : today + 1),
                                title.getText().toString());
                    });
                }
            }
        } finally {
            db.semesterDao().deleteById(id);
        }
    }

    @Test public void widgetLayoutsInflateWithRemoteViews() {
        android.app.Instrumentation runner = InstrumentationRegistry.getInstrumentation();
        Context context = runner.getTargetContext();
        runner.runOnMainSync(() -> {
            android.widget.FrameLayout host = new android.widget.FrameLayout(context);
            android.widget.RemoteViews widget = new android.widget.RemoteViews(context.getPackageName(), R.layout.widget_timetable);
            assertNotNull(widget.apply(context, host).findViewById(R.id.lv_courses));
            android.widget.RemoteViews row = new android.widget.RemoteViews(context.getPackageName(), R.layout.widget_timetable_item);
            row.setInt(R.id.color_dot, "setColorFilter", android.graphics.Color.BLUE);
            assertNotNull(row.apply(context, host).findViewById(R.id.widget_row));
        });
    }
}

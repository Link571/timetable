package com.example.timetable;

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
        com.example.timetable.data.database.AppDatabase db = androidx.room.Room.inMemoryDatabaseBuilder(
                context, com.example.timetable.data.database.AppDatabase.class).build();
        try {
            com.example.timetable.data.model.Semester term = new com.example.timetable.data.model.Semester();
            term.setName("Test");
            term.setActive(true);
            term.setTotalWeeks(16);
            int id = (int) db.semesterDao().insert(term);
            com.example.timetable.data.model.Course course = new com.example.timetable.data.model.Course();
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

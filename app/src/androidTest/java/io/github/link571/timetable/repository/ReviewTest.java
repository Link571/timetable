package io.github.link571.timetable.repository;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.link571.timetable.MainActivity;
import io.github.link571.timetable.R;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.*;
import io.github.link571.timetable.ui.course.CourseEditDialogFragment;
import io.github.link571.timetable.util.*;
import java.io.*;
import java.util.*;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;

public class ReviewTest {
    private final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final AppDatabase db = AppDatabase.getInstance(app);
    private final File file = new File(app.getCacheDir(),"review-test.json");
    private final Uri uri = Uri.fromFile(file);
    private final SemesterArchive archive = new SemesterArchive(app);
    private int firstId;
    private int oldMode, oldLead;

    private int term(String name, boolean active) {
        Semester term = new Semester();
        term.setName(name);
        term.setActive(active);
        term.setStartDate(DateUtils.parseMonday("2026-09-07"));
        term.setTotalWeeks(18);
        return (int)db.semesterDao().insert(term);
    }

    private Course course(int day, int period, int duration, Integer... weeks) {
        Course c = new Course();
        c.setName("Math" + day);
        c.setClassroom("A203");
        c.setDayOfWeek(day);
        c.setSemesterId(firstId);
        c.setStartPeriod(period);
        c.setDuration(duration);
        c.setWeekPattern(Arrays.asList(weeks));
        return c;
    }

    @Before public void setup() {
        Assume.assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        oldMode = PreferenceUtils.getWeekMode(app);
        oldLead = PreferenceUtils.getReminderMinutes(app);
        firstId = term("First",true);
        db.semesterDao().updateSchedule(firstId, PreferenceUtils.snapshot(new int[]{5,5,2},PreferenceUtils.DEFAULT_PERIOD_TIMES));
        PreferenceUtils.cacheActive(app,db.semesterDao().getActiveSemesterSync());
    }

    @After public void cleanup() {
        if (firstId == 0) return;
        for (Semester t : db.semesterDao().getAllSemestersSync()) {
            db.semesterDao().deleteById(t.getId());
        }
        PreferenceUtils.cacheActive(app,null);
        PreferenceUtils.setWeekMode(app,oldMode);
        PreferenceUtils.setReminderMinutes(app,oldLead);
        file.delete();
    }

    @Test public void notesOnlyEditAndReexportRetainOriginalSchedule() throws Exception {
        for (Course c : Arrays.asList(course(1,13,1,1),course(2,12,2,1),course(3,1,1,1,19)))
            db.courseDao().insert(c);
        archive.exportTo(uri);
        var original = archive.importFrom(uri);
        int restored = archive.restore(original,original.counts,original.times,true);
        List<Course> rows = db.courseDao().getCoursesBySemesterSync(restored);
        try (var scenario = ActivityScenario.<MainActivity>launch(new Intent(app,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            onView(withId(R.id.nav_view)).check(matches(isDisplayed()));
            for (Course c : rows) {
                var dialog = CourseEditDialogFragment.newInstance(c,0,0);
                scenario.onActivity(a -> dialog.showNow(a.getSupportFragmentManager(),"editor"));
                long limit = SystemClock.elapsedRealtime()+5000;
                boolean[] ready = {false};
                while (!ready[0] && SystemClock.elapsedRealtime()<limit) {
                    SystemClock.sleep(50);
                    scenario.onActivity(a -> ready[0] = dialog.requireDialog().findViewById(R.id.btn_save).isEnabled());
                }
                assertTrue(ready[0]);
                scenario.onActivity(a -> {
                    android.widget.EditText notes = dialog.requireDialog().findViewById(R.id.et_notes);
                    notes.setText("Changed");
                    assertEquals(android.view.View.VISIBLE,dialog.requireDialog().findViewById(R.id.retained_info).getVisibility());
                });
                onView(withId(R.id.btn_save)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
                limit = SystemClock.elapsedRealtime()+5000;
                while (!"Changed".equals(db.courseDao().getCourseByIdSync(c.getId()).getNotes())
                        && SystemClock.elapsedRealtime()<limit) SystemClock.sleep(50);
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            }
        }
        archive.exportTo(uri);
        List<Course> after = archive.importFrom(uri).courses;
        assertEquals(3,after.size());
        for (int i = 0; i < 3; i++) {
            Course c = after.get(i), before = original.courses.get(i);
            assertEquals("Changed",c.getNotes());
            assertEquals(before.getStartPeriod(),c.getStartPeriod());
            assertEquals(before.getDuration(),c.getDuration());
            assertEquals(before.getWeekPattern(),c.getWeekPattern());
        }
        assertTrue(ArchiveReview.check(after,19,13).issues.isEmpty());
    }

    @Test public void allSemesterBackupRemapsProfilesAndRules() throws Exception {
        int second = term("Second",false);
        String[] custom = PreferenceUtils.DEFAULT_PERIOD_TIMES.clone();
        custom[0] = "08:30-08:50";
        db.semesterDao().updateSchedule(second,PreferenceUtils.snapshot(new int[]{5,5,2},custom));
        String rule = "20260912-20260912-补课";
        db.semesterDao().updateSpecialDays(second,new org.json.JSONObject().put(rule,20260907).toString());
        db.courseDao().insert(course(6,1,1,1));
        PreferenceUtils.setReminderMinutes(app,30);
        FullBackup backup = new FullBackup(app);
        backup.exportTo(uri,true);
        PreferenceUtils.setReminderMinutes(app,10);
        var plan = backup.read(uri);
        assertEquals(2,plan.terms.size());
        assertEquals(1,ScheduleRules.weekendCount(plan.active().courses));
        int newId = backup.restore(plan,true,true);
        assertNotEquals(firstId,newId);
        assertEquals(30,PreferenceUtils.getReminderMinutes(app));
        assertEquals(newId,db.semesterDao().getActiveSemesterSync().getId());
        assertEquals(4,db.semesterDao().getAllSemestersSync().size());
        assertEquals(1,db.courseDao().getCoursesBySemesterSync(newId).size());
        for (Semester t : db.semesterDao().getAllSemestersSync()) if (t.getId() != second && t.getName().equals("Second")) {
            assertEquals(custom[0],PreferenceUtils.timesFor(app,t)[0]);
            assertEquals(20260907,SpecialDays.rules(t).get(rule).intValue());
        }
    }

    @Test public void invalidSecondSemesterRollsBackFirstInsert() throws Exception {
        term("Second",false);
        FullBackup backup = new FullBackup(app);
        backup.exportTo(uri,false);
        var plan = backup.read(uri);
        plan.terms.get(1).term.setName(null);
        try {
            backup.restore(plan,false,false);
            fail("Should roll back");
        } catch (RuntimeException expected) {
            assertEquals(2,db.semesterDao().getAllSemestersSync().size());
            assertEquals(firstId,db.semesterDao().getActiveSemesterSync().getId());
        }
    }

    @Test public void modesFollowViewedWeekAndSurviveRecreation() throws Exception {
        Semester term = db.semesterDao().getByIdSync(firstId);
        term.setStartDate(DateUtils.getNearestMonday(System.currentTimeMillis()));
        db.semesterDao().update(term);
        db.courseDao().insert(course(6,1,2,1));
        PreferenceUtils.setWeekMode(app,PreferenceUtils.WEEK_MODE_SMART);
        try (var scenario = ActivityScenario.<MainActivity>launch(new Intent(app,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            InstrumentationRegistry.getInstrumentation().getUiAutomation().waitForIdle(400,5000);
            onView(withId(R.id.header_row)).check(matches(hasChildCount(8)));
            onView(withId(R.id.next)).perform(click());
            InstrumentationRegistry.getInstrumentation().getUiAutomation().waitForIdle(400,5000);
            onView(withId(R.id.header_row)).check(matches(hasChildCount(6)));
            onView(withId(R.id.navigation_notifications)).perform(click());
            onView(withId(R.id.menu_display)).perform(click());
            onView(withId(R.id.week_smart)).check(matches(isChecked()));
            onView(withId(R.id.week_full)).perform(click());
            scenario.recreate();
            onView(withId(R.id.week_full)).check(matches(isChecked()));
            onView(withId(R.id.navigation_home)).perform(click());
            onView(withId(R.id.header_row)).check(matches(hasChildCount(8)));
            onView(withId(R.id.navigation_notifications)).perform(click());
            onView(withId(R.id.menu_display)).perform(click());
            onView(withId(R.id.week_workdays)).perform(click());
            onView(withId(R.id.navigation_home)).perform(click());
            onView(withId(R.id.header_row)).check(matches(hasChildCount(6)));
        }
    }

    @Test public void backupPreviewCanEnableSmartMode() throws Exception {
        PreferenceUtils.setWeekMode(app,PreferenceUtils.WEEK_MODE_NORMAL);
        Course saturday = course(6,1,1,1);
        saturday.setWeekPattern(WeekPatternUtils.generatePattern(18,WeekPatternUtils.PRESET_ALL,null));
        db.courseDao().insert(saturday);
        new FullBackup(app).exportTo(uri,true);
        try (var scenario = ActivityScenario.<MainActivity>launch(new Intent(app,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            onView(withId(R.id.nav_view)).check(matches(isDisplayed()));
            var dialog = io.github.link571.timetable.ui.settings.ArchiveDialog.backup(uri);
            scenario.onActivity(a -> dialog.showNow(a.getSupportFragmentManager(),"full"));
            boolean[] ready = {false};
            long deadline = SystemClock.elapsedRealtime()+5000;
            while (!ready[0] && SystemClock.elapsedRealtime()<deadline) {
                SystemClock.sleep(50);
                scenario.onActivity(a -> {
                    android.widget.ListView list = dialog.requireDialog().findViewById(android.R.id.list);
                    ready[0] = list.getCount() > 1;
                });
            }
            assertTrue(ready[0]);
            var root = androidx.test.espresso.matcher.RootMatchers.isDialog();
            onView(withText(org.hamcrest.Matchers.containsString("包含 1 条周末安排"))).inRoot(root).perform(click());
            onView(withText("确认导入")).inRoot(root).perform(click());
            deadline = SystemClock.elapsedRealtime()+5000;
            while (db.semesterDao().getActiveSemesterSync().getId() == firstId && SystemClock.elapsedRealtime()<deadline)
                SystemClock.sleep(50);
            assertNotEquals(firstId,db.semesterDao().getActiveSemesterSync().getId());
            InstrumentationRegistry.getInstrumentation().getUiAutomation().waitForIdle(350,5000);
            scenario.onActivity(a -> assertEquals(8,((android.view.ViewGroup)a.findViewById(R.id.header_row)).getChildCount()));
            assertEquals(PreferenceUtils.WEEK_MODE_SMART,PreferenceUtils.getWeekMode(app));
            scenario.onActivity(a -> PreferenceUtils.setWeekMode(app,PreferenceUtils.WEEK_MODE_NORMAL));
            scenario.onActivity(a -> assertEquals(6,((android.view.ViewGroup)a.findViewById(R.id.header_row)).getChildCount()));
            assertEquals(PreferenceUtils.WEEK_MODE_NORMAL,PreferenceUtils.getWeekMode(app));
        }
    }

    @Test public void corruptBackupRejectedBeforeSwitching() throws Exception {
        term("Second",false);
        FullBackup backup = new FullBackup(app);
        backup.exportTo(uri,false);
        JSONObject bad;
        try (Scanner scanner = new Scanner(file, "UTF-8")) {
            bad = new JSONObject(scanner.useDelimiter("\\A").next());
        }
        bad.getJSONArray("semesters").getJSONObject(1).getJSONArray("schedule").put(3,"25:00-26:00");
        try {
            FullBackup.parse(bad);
            fail("Invalid schedule was accepted");
        } catch (JSONException expected) {
            assertEquals(2,db.semesterDao().getAllSemestersSync().size());
            assertEquals(firstId,db.semesterDao().getActiveSemesterSync().getId());
        }
    }

    @Test public void archiveLimitCheckedBeforeOpeningDestination() throws Exception {
        Course row = course(1,1,1,1);
        db.runInTransaction(() -> {
            for (int i=0;i<2000;i++) db.courseDao().insert(row);
        });
        archive.exportTo(uri);
        assertEquals(2000,archive.importFrom(uri).courses.size());
        db.courseDao().insert(row);
        try {
            archive.exportTo(uri);
            fail("Should refuse oversized archive");
        } catch (IllegalArgumentException expected) {
            assertEquals(2000,archive.importFrom(uri).courses.size());
        }
    }
}

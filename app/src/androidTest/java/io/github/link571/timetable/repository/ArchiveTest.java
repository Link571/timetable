package io.github.link571.timetable.repository;

import android.app.Application;
import android.content.Intent;
import android.net.Uri;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.link571.timetable.MainActivity;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.*;
import io.github.link571.timetable.ui.settings.ArchiveDialog;
import io.github.link571.timetable.ui.timetable.*;
import io.github.link571.timetable.ui.widget.WidgetRemoteViewsFactory;
import io.github.link571.timetable.util.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;

public class ArchiveTest {
    private final Application app = (Application) InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
    private final AppDatabase db = AppDatabase.getInstance(app);
    private final SemesterArchive archive = new SemesterArchive(app);
    private final File file = new File(app.getCacheDir(), "archive-regression.json");
    private final Uri uri = Uri.fromFile(file);

    private JSONObject sample() throws Exception {
        try (InputStream in = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("example-semester.json");
             Scanner scanner = new Scanner(in,"UTF-8")) {
            return new JSONObject(scanner.useDelimiter("\\A").next());
        }
    }

    private SemesterArchive.Preview read(JSONObject json) throws Exception {
        try (FileOutputStream stream = new FileOutputStream(file)) {
            stream.write(json.toString().getBytes("UTF-8"));
        }
        var preview = archive.importFrom(uri);
        assertEquals(11, preview.courses.size());
        return preview;
    }

    @After public void cleanup() { file.delete(); }

    @Test public void legacyBoundsAndNewCivilFormat() throws Exception {
        JSONObject data = sample();
        JSONObject first = data.getJSONArray("courses").getJSONObject(0);
        for (int[] change : new int[][]{{13,1,1},{12,2,1},{1,1,19},{1,1,1}}) {
            first.put("start",change[0]).put("duration",change[1]).put("weeks",new JSONArray().put(change[2]));
            var draft = read(data);
            var review = ArchiveReview.check(draft.courses,18,12);
            assertEquals(change[0] == 1 && change[2] == 1,review.issues.isEmpty());
            if (!review.issues.isEmpty()) assertSame(draft.courses.get(0),review.issues.get(0).course);
        }
        TimeZone original = TimeZone.getDefault();
        try {
            JSONObject roundTrip = sample();
            for (String zone : Arrays.asList("Asia/Shanghai","UTC","America/Los_Angeles","Asia/Shanghai")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone));
                var preview = read(roundTrip);
                long monday = preview.term.getStartDate();
                assertEquals("2026-09-07",DateUtils.civilDate(read(sample()).term.getStartDate()));
                assertEquals("2026-09-07",DateUtils.civilDate(monday));
                assertEquals("2026-09-14",DateUtils.civilDate(DateUtils.getDateForDay(monday,2,1).getTimeInMillis()));
                assertEquals("2027-01-04",DateUtils.civilDate(DateUtils.getDateForDay(monday,18,1).getTimeInMillis()));
                roundTrip = SemesterArchive.encode(preview.term,preview.courses);
                assertEquals(2,roundTrip.getInt("format"));
                assertEquals("2026-09-07",roundTrip.getString("monday"));
            }
        } finally { TimeZone.setDefault(original); }
    }

    @Test public void cancelPreviewLeavesCurrentSemesterAndScheduleAlone() throws Exception {
        Assume.assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        var data = sample();
        data.getJSONArray("courses").getJSONObject(0).put("start",13);
        var draft = read(data);
        int id = (int) db.semesterDao().insert(draft.term);
        String[] before = PreferenceUtils.getPeriodTimes(app);
        try (var scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(io.github.link571.timetable.R.id.nav_view)).check(matches(isDisplayed()));
            scenario.onActivity(a -> ArchiveDialog.open(uri).showNow(a.getSupportFragmentManager(),"preview"));
            var dialog = androidx.test.espresso.matcher.RootMatchers.isDialog();
            var ready = new CountDownLatch(1);
            scenario.onActivity(a -> {
                ArchiveDialog preview = (ArchiveDialog) a.getSupportFragmentManager().findFragmentByTag("preview");
                android.widget.ListView list = preview.requireDialog().findViewById(android.R.id.list);
                if (list.getCount() > 1) ready.countDown();
                else list.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                    if (list.getCount() > 1) ready.countDown();
                });
            });
            assertTrue(ready.await(5,TimeUnit.SECONDS));
            onView(withText("确认导入")).inRoot(dialog).check(matches(org.hamcrest.Matchers.not(isEnabled())));
            onView(withText("取消")).inRoot(dialog).perform(click());
            assertEquals(id,db.semesterDao().getActiveSemesterSync().getId());
            assertEquals(1,db.semesterDao().getAllSemestersSync().size());
            assertArrayEquals(before,PreferenceUtils.getPeriodTimes(app));
        } finally { db.semesterDao().deleteById(id); }
    }

    @Test public void warningNeedsConsentAndNeverTruncates() throws Exception {
        Assume.assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        JSONObject data = sample();
        data.getJSONArray("courses").getJSONObject(0).put("start",12)
                .put("weeks",new JSONArray().put(1).put(19));
        var preview = read(data);
        int[] counts = {5,5,2};
        String[] times = PreferenceUtils.DEFAULT_PERIOD_TIMES.clone();
        try {
            archive.restore(preview,counts,times,false);
            fail("Expected explicit consent");
        } catch (IllegalStateException expected) {
            assertTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        }
        archive.restore(preview,counts,times,true);
        int id = db.semesterDao().getActiveSemesterSync().getId();
        try {
            var records = db.courseDao().getCoursesBySemesterSync(id);
            assertEquals(11,records.size());
            Course first = records.get(0);
            assertEquals(12,first.getStartPeriod());
            assertEquals(2,first.getDuration());
            assertEquals(Arrays.asList(1,19),first.getWeekPattern());
        } finally {
            db.semesterDao().deleteById(id);
            PreferenceUtils.selectSchedule(app,0,null,null);
            PreferenceUtils.forgetSchedule(app,id);
        }
    }

    @Test public void fullRoundTripPreservesAllRecords() throws Exception {
        Assume.assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        var draft = read(sample());
        int[] counts = PreferenceUtils.getPeriodCounts(app);
        String[] times = PreferenceUtils.getPeriodTimes(app);
        List<Integer> inserted = new ArrayList<>();
        try {
            for (int i = 0; i < 2; i++) {
                archive.restore(draft,counts,times,false);
                int id = db.semesterDao().getActiveSemesterSync().getId();
                inserted.add(id);
                assertEquals(11,db.courseDao().getCoursesBySemesterSync(id).size());
                archive.exportTo(uri);
                var next = archive.importFrom(uri);
                assertFalse(next.legacy);
                assertEquals(SemesterArchive.encode(draft.term,draft.courses).getJSONArray("courses").toString(),
                        SemesterArchive.encode(next.term,next.courses).getJSONArray("courses").toString());
                draft = next;
            }
        } finally {
            for (int id : inserted) db.semesterDao().deleteById(id);
            PreferenceUtils.selectSchedule(app,0,counts,times);
            for (int id : inserted) PreferenceUtils.forgetSchedule(app,id);
        }
    }

    @Test public void sameDayGridWidgetAndReminderAfterImport() throws Exception {
        Assume.assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        var data = sample();
        var draft = read(data);
        long monday = DateUtils.getNearestMonday(System.currentTimeMillis());
        draft.term.setStartDate(monday);
        int[] counts = PreferenceUtils.getPeriodCounts(app);
        String[] times = PreferenceUtils.getPeriodTimes(app);
        archive.restore(draft,counts,times,false);
        Semester term = db.semesterDao().getActiveSemesterSync();
        int id = term.getId();
        try {
            List<Course> all = db.courseDao().getCoursesBySemesterSync(id);
            Course first = all.get(0);
            int key = SpecialDays.key(DateUtils.getDateForDay(monday,1,1));
            long mondayId = ScheduleRules.occurrenceId(key,first.getId());
            var factory = new WidgetRemoteViewsFactory(app,new Intent().putExtra("period","WEEK"));
            factory.onDataSetChanged();
            assertEquals(mondayId,factory.getItemId(0));
            var seen = new java.util.HashSet<Long>();
            long trigger = ReminderPlan.next(term, all, SpecialDays.load(app,term),times,15,monday-86400000L,0,(c,k)->fail());
            ReminderPlan.next(term,all,SpecialDays.load(app,term),times,15,trigger,trigger,(c,k)->seen.add(k));
            assertTrue(seen.contains(mondayId));

            CountDownLatch loaded = new CountDownLatch(1);
            TimetableViewModel[] vm = new TimetableViewModel[1];
            androidx.lifecycle.Observer<List<GridItem>> observer = rows -> {
                for (GridItem row : rows) if (row.period == 1)
                    for (Course c : row.at(1)) if (c.getId() == first.getId()) loaded.countDown();
            };
            var instrumentation = InstrumentationRegistry.getInstrumentation();
            instrumentation.runOnMainSync(() -> {
                vm[0] = new TimetableViewModel(app);
                vm[0].getGridData().observeForever(observer);
            });
            try { assertTrue(loaded.await(5,TimeUnit.SECONDS)); }
            finally { instrumentation.runOnMainSync(() -> vm[0].getGridData().removeObserver(observer)); }

            int saturday = SpecialDays.key(DateUtils.getDateForDay(monday,1,6));
            int nextMonday = SpecialDays.key(DateUtils.getDateForDay(monday,2,1));
            var prefs = SpecialDays.prefs(app,term);
            for (int from : new int[]{key,nextMonday}) {
                prefs.edit().putInt(saturday+"-"+saturday,from).apply();
                factory.onDataSetChanged();
                Set<Long> ids = new HashSet<>();
                for (int i=0;i<factory.getCount();i++) assertTrue(ids.add(factory.getItemId(i)));
                assertTrue(ids.contains(mondayId));
                assertTrue(ids.contains(ScheduleRules.occurrenceId(saturday,first.getId())));
                factory.onDataSetChanged();
                assertEquals(mondayId,factory.getItemId(0));
            }
            prefs.edit().clear().apply();
            factory.onDataSetChanged();
            for (int i=0;i<factory.getCount();i++)
                assertNotEquals(ScheduleRules.occurrenceId(saturday,first.getId()),factory.getItemId(i));
        } finally {
            db.semesterDao().deleteById(id);
            SpecialDays.forget(app,id);
            PreferenceUtils.selectSchedule(app,0,counts,times);
            PreferenceUtils.forgetSchedule(app,id);
        }
    }
}

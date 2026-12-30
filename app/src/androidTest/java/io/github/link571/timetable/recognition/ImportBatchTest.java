package io.github.link571.timetable.recognition;

import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import androidx.lifecycle.ViewModelProvider;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.startsWith;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.*;
import io.github.link571.timetable.util.*;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;

public class ImportBatchTest {
    private final Context app=InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final AppDatabase db=AppDatabase.getInstance(app);
    private Semester term;
    private Draft draft(int day, String name) {
        Draft d=new Draft();
        d.day=day; d.start=1; d.duration=2; d.name=name; d.room="A203"; d.weeks="1-16周";
        return d;
    }

    @Before public void setup() {
        Assume.assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        term=new Semester();
        term.setName("导入测试"); term.setTotalWeeks(18); term.setStartDate(DateUtils.parseMonday("2026-09-07"));
    }

    @After public void cleanup() {
        if(term!=null) {
            for(Semester semester:db.semesterDao().getAllSemestersSync())
                if ("导入测试".equals(semester.getName())) db.semesterDao().deleteById(semester.getId());
            PreferenceUtils.cacheActive(app,null);
        }
    }

    private void waitForStep(ActivityScenario<ScanActivity> scenario, ScanModel.Step step) {
        java.util.concurrent.atomic.AtomicBoolean ready=new java.util.concurrent.atomic.AtomicBoolean();
        long until=android.os.SystemClock.elapsedRealtime()+8000;
        do {
            scenario.onActivity(a -> {
                ScanModel model=new ViewModelProvider(a).get(ScanModel.class);
                ready.set(model.step==step && model.status.getValue().isEmpty());
            });
            if (ready.get()) return;
            android.os.SystemClock.sleep(50);
        } while(android.os.SystemClock.elapsedRealtime()<until);
        fail("Expected "+step);
    }

    @Test public void compareReplaceAndUndoFromResultScreen() {
        ImportBatch first=ImportPlan.prepare(Collections.singletonList(draft(1,"数学")),18,
                PreferenceUtils.getTotalPeriodCount(app),Collections.emptyList()).save(app,term);
        int id=first.term.getId();
        try (ActivityScenario<ScanActivity> scenario=ActivityScenario.launch(ScanActivity.class)) {
            scenario.onActivity(a -> {
                ScanModel model=new ViewModelProvider(a).get(ScanModel.class);
                model.semesters=Collections.singletonList(first.term);
                model.choice=1;
                model.drafts.add(draft(2,"数学"));
                model.go(ScanModel.Step.TARGET);
            });
            onView(withText("更新旧课表 · 逐项对照")).perform(scrollTo(),click());
            onView(withText("检查重复与冲突")).perform(click());
            waitForStep(scenario,ScanModel.Step.DIFF);
            onView(withText(startsWith("跳过此条 ·"))).perform(scrollTo(),click());
            onView(withText(startsWith("替换 · 数学"))).perform(click());
            onView(withText("预览变更与冲突")).perform(click());
            waitForStep(scenario,ScanModel.Step.CONFIRM);
            onView(withText("确认导入 · 1 条变更")).perform(click());
            waitForStep(scenario,ScanModel.Step.DONE);
            assertEquals(2,db.courseDao().getCoursesBySemesterSync(id).get(0).getDayOfWeek());
            onView(withText("撤销本次导入")).perform(scrollTo(),click());
            onView(withText("撤销")).perform(click());
            waitForStep(scenario,ScanModel.Step.REVIEW);
            assertEquals(1,db.courseDao().getCoursesBySemesterSync(id).get(0).getDayOfWeek());
        }
    }

    @Test public void changedRowsBlockUndoAndNewTermCanBeUndone() {
        int periods=PreferenceUtils.getTotalPeriodCount(app);
        List<Draft> rows=Arrays.asList(draft(1,"数学"),draft(3,"数学"),draft(6,"体育"));
        ImportBatch first=ImportPlan.prepare(rows,18,periods,Collections.emptyList()).save(app,term);
        int id=first.term.getId();
        List<Course> old=db.courseDao().getCoursesBySemesterSync(id);
        assertEquals(3,old.size());
        Course mon=old.stream().filter(c->c.getDayOfWeek()==1).findFirst().get();
        mon.setNotes("保留"); mon.setColor(987);
        db.courseDao().update(mon);
        Course sat=old.stream().filter(c->c.getDayOfWeek()==6).findFirst().get();
        ImportReview review=new ImportReview(Arrays.asList(draft(2,"数学"),draft(3,"数学"),draft(5,"英语")),
                18,periods,old,true);
        review.choose(review.changes.get(0),mon,false);
        review.remove.add(sat);
        ImportPlan plan=review.plan();
        ImportBatch batch=plan.save(app,first.term);
        Course moved=db.courseDao().getCourseByIdSync(mon.getId());
        assertEquals(2,moved.getDayOfWeek());
        assertEquals("保留",moved.getNotes());
        assertEquals(987,moved.getColor());
        assertNull(db.courseDao().getCourseByIdSync(sat.getId()));
        assertThrows(IllegalArgumentException.class,()->plan.save(app,first.term));
        moved.setNotes("后来编辑");
        db.courseDao().update(moved);
        assertThrows(IllegalArgumentException.class,()->batch.undo(app));
        assertEquals("后来编辑",db.courseDao().getCourseByIdSync(mon.getId()).getNotes());
        moved.setNotes("保留");
        db.courseDao().update(moved);
        batch.undo(app);
        assertTrue(ImportPlan.sameRows(old,db.courseDao().getCoursesBySemesterSync(id)));
        assertThrows(IllegalArgumentException.class,()->first.undo(app));
        ImportBatch another=ImportPlan.prepare(rows,18,periods,Collections.emptyList()).save(app,term);
        another.undo(app);
        assertEquals(id,db.semesterDao().getActiveSemesterSync().getId());
        assertNull(db.semesterDao().getByIdSync(another.term.getId()));
    }
}

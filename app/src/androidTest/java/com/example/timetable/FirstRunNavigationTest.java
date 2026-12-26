package com.example.timetable;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.timetable.data.database.AppDatabase;
import com.example.timetable.data.model.Semester;
import com.example.timetable.util.PreferenceUtils;

import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.swipeDown;
import static androidx.test.espresso.action.ViewActions.swipeUp;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
public class FirstRunNavigationTest {
    private static void await(java.util.function.BooleanSupplier ready) {
        long until = SystemClock.elapsedRealtime() + 5000;
        while (!ready.getAsBoolean() && SystemClock.elapsedRealtime() < until) SystemClock.sleep(50);
        assertTrue(ready.getAsBoolean());
    }

    private static ActivityScenario<MainActivity> launchEditorHost() {
        // An explicit intent skips the launcher animation that consumes the first tap.
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        return ActivityScenario.launch(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Test public void semesterCardsSelectAndDeleteOnlyTheTarget() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = AppDatabase.getInstance(context);
        assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        String[] names = {"大三上学期", "大二下学期", "大二上学期"};
        int[] ids = new int[names.length];
        for (int i = 0; i < names.length; i++) {
            Semester term = new Semester();
            term.setName(names[i]);
            term.setStartDate(1788739200000L - i * 182L * 86400000L);
            term.setTotalWeeks(16);
            term.setActive(i == 0);
            ids[i] = (int) db.semesterDao().insert(term);
        }
        try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
            onView(withId(R.id.navigation_notifications)).perform(click());
            onView(withId(R.id.menu_semester)).perform(click());
            onView(withId(R.id.btn_add_semester)).check(matches(isDisplayed()));
            onView(org.hamcrest.Matchers.allOf(withId(R.id.current_badge), isDisplayed()))
                    .check(matches(withText(R.string.current_semester_badge)));
            onView(withText(names[1])).perform(click());
            await(() -> db.semesterDao().getByIdSync(ids[1]).isActive());
            onView(withContentDescription(context.getString(R.string.edit_named_semester, names[0]))).perform(click());
            onView(withText(R.string.cancel)).perform(click());
            for (int i : new int[]{2, 1, 0}) {
                String label = context.getString(R.string.delete_named_semester, names[i]);
                onView(withContentDescription(label)).perform(click());
                onView(withText(context.getString(R.string.confirm_delete_semester, names[i]))).check(matches(isDisplayed()));
                if (i == 2) {
                    onView(withText(R.string.cancel)).perform(click());
                    onView(withContentDescription(label)).perform(click());
                }
                onView(withText(R.string.confirm_delete)).perform(click());
                await(() -> db.semesterDao().getByIdSync(ids[i]) == null);
                if (i > 0) assertTrue(db.semesterDao().getByIdSync(ids[i - 1]).isActive());
            }
            onView(withId(R.id.semester_empty)).check(matches(isDisplayed()));
        } finally {
            for (int id : ids) db.semesterDao().deleteById(id);
        }
    }

    @Test public void settingsReopensAtMenuAfterSwitchingTabs() {
        try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
            onView(withId(R.id.navigation_notifications)).perform(click());
            for (int tab : new int[]{R.id.navigation_home, R.id.navigation_dashboard}) {
                onView(withId(R.id.menu_theme)).perform(click());
                if (tab == R.id.navigation_home) scenario.recreate();
                onView(withId(R.id.panel_theme)).check(matches(isDisplayed()));
                onView(withId(tab)).perform(click());
                onView(withId(R.id.navigation_notifications)).perform(click());
                onView(withId(R.id.settings_menu)).check(matches(isDisplayed()));
            }
        }
    }

    @Test public void courseFormScrollsBackWithoutLosingDraft() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = AppDatabase.getInstance(context);
        assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        Semester term = new Semester();
        term.setName("Scroll test");
        term.setStartDate(System.currentTimeMillis());
        term.setTotalWeeks(16);
        term.setActive(true);
        int id = (int) db.semesterDao().insert(term);
        try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
            onView(withId(R.id.navigation_dashboard)).perform(click());
            onView(withId(R.id.fab_add_course)).perform(click());
            onView(withId(R.id.et_name)).perform(replaceText("Math"), closeSoftKeyboard());
            onView(withId(R.id.course_form)).perform(swipeUp(), swipeUp());
            onView(withId(R.id.et_notes)).check(matches(isDisplayed()));
            onView(withId(R.id.et_notes)).perform(replaceText("Draft"), closeSoftKeyboard());
            onView(withId(R.id.course_form)).perform(swipeDown(), swipeDown());
            onView(withId(R.id.et_name)).check(matches(isDisplayed())).check(matches(withText("Math")));
            onView(withId(R.id.et_notes)).check(matches(withText("Draft")));
            onView(withId(R.id.btn_save)).check(matches(isDisplayed()));
        } finally {
            db.semesterDao().deleteById(id);
        }
    }

    @Test public void weekendGridFitsAndSwipesBothWays() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = AppDatabase.getInstance(context);
        assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        int previous = PreferenceUtils.getWeekMode(context);
        Semester term = new Semester();
        term.setName("Weekend");
        term.setStartDate(System.currentTimeMillis());
        term.setTotalWeeks(16);
        term.setActive(true);
        int id = (int) db.semesterDao().insert(term);
        PreferenceUtils.setWeekMode(context, PreferenceUtils.WEEK_MODE_WEEKEND);
        try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
            onView(withId(R.id.week_viewport)).perform(androidx.test.espresso.action.ViewActions.swipeLeft());
            onView(withId(R.id.tv_week_info)).check(matches(withText("第 2 周 ▾")));
            // The incoming week starts off-screen. Wait for it to be available for the reverse gesture.
            java.util.concurrent.atomic.AtomicBoolean centered = new java.util.concurrent.atomic.AtomicBoolean();
            await(() -> {
                scenario.onActivity(activity -> centered.set(
                        activity.findViewById(R.id.timetable_container).getTranslationX() == 0f));
                return centered.get();
            });
            onView(withId(R.id.week_viewport)).perform(androidx.test.espresso.action.ViewActions.swipeRight());
            onView(withId(R.id.tv_week_info)).check(matches(withText("第 1 周 ▾")));
            scenario.onActivity(activity -> {
                android.view.ViewGroup header = activity.findViewById(R.id.header_row);
                android.view.View viewport = activity.findViewById(R.id.week_viewport);
                assertTrue(header.getChildCount() == 8 && header.getWidth() == viewport.getWidth());
                assertTrue(!viewport.canScrollHorizontally(1) && !viewport.canScrollHorizontally(-1));
            });
        } finally {
            PreferenceUtils.setWeekMode(context, previous);
            db.semesterDao().deleteById(id);
        }
    }

    @Test public void floatingBarAllowsScrollingToLastPeriodAndDraggingBetweenTabs() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = AppDatabase.getInstance(context);
        assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        assumeTrue(com.example.timetable.util.PreferenceUtils.appearance(context,
                com.example.timetable.util.PreferenceUtils.GLASS) != 0);
        Semester term = new Semester();
        term.setName("Glass test");
        term.setStartDate(System.currentTimeMillis());
        term.setTotalWeeks(16);
        term.setActive(true);
        int id = (int) db.semesterDao().insert(term);
        try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
            onView(withId(R.id.grid)).check(matches(isDisplayed()));
            scenario.onActivity(activity -> {
                android.widget.ScrollView scroll = activity.findViewById(R.id.period_scroll);
                scroll.scrollTo(0, Integer.MAX_VALUE);
                android.view.View grid = activity.findViewById(R.id.grid);
                android.view.View bar = activity.findViewById(R.id.nav_view);
                int[] pos = new int[2];
                grid.getLocationOnScreen(pos);
                int bottom = pos[1] + grid.getHeight();
                bar.getLocationOnScreen(pos);
                assertTrue(grid.getHeight() > 0 && bottom <= pos[1]);
            });
            onView(withId(R.id.nav_view)).perform(androidx.test.espresso.action.ViewActions.swipeRight());
            onView(withId(R.id.settings_menu)).check(matches(isDisplayed()));
            onView(withId(R.id.nav_view)).perform(androidx.test.espresso.action.ViewActions.swipeLeft());
            onView(withId(R.id.grid)).check(matches(isDisplayed()));
        } finally {
            db.semesterDao().deleteById(id);
        }
    }

    @Test public void firstCourseAppearsWithoutRestart() throws java.util.concurrent.TimeoutException {
        verifyFirstCourse(R.id.navigation_home);
    }

    @Test public void createSemesterFromCourseList() throws java.util.concurrent.TimeoutException {
        verifyFirstCourse(R.id.navigation_dashboard);
    }

    @Test public void createSemesterFromSettings() throws java.util.concurrent.TimeoutException {
        verifyFirstCourse(R.id.navigation_notifications);
    }

    private void verifyFirstCourse(int entryTab) throws java.util.concurrent.TimeoutException {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = AppDatabase.getInstance(context);
        assumeTrue("Requires a fresh install", db.semesterDao().getAllSemestersSync().isEmpty());
        String name = "Navigation test " + SystemClock.elapsedRealtime();
        try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
            if (entryTab == R.id.navigation_home) {
                onView(withId(R.id.tv_empty)).perform(click());
            } else {
                onView(withId(entryTab)).perform(click());
                if (entryTab == R.id.navigation_notifications) {
                    onView(withId(R.id.menu_semester)).perform(click());
                }
                onView(withId(entryTab == R.id.navigation_dashboard
                        ? R.id.fab_add_course : R.id.btn_add_semester)).perform(click());
            }
            onView(withHint(R.string.semester_name_hint)).perform(replaceText(name), closeSoftKeyboard());
            onView(withId(android.R.id.button1)).perform(click());
            await(() -> db.semesterDao().getActiveSemesterSync() != null);
            Semester term = db.semesterDao().getActiveSemesterSync();
            onView(withId(entryTab)).check(matches(isSelected()));
            if (entryTab != R.id.navigation_dashboard) onView(withId(R.id.navigation_dashboard)).perform(click());
            onView(withId(R.id.fab_add_course)).perform(click());
            onView(withId(R.id.et_name)).perform(replaceText("Math"));
            onView(withId(R.id.et_classroom)).perform(replaceText("A203"), closeSoftKeyboard());
            onView(withId(R.id.btn_save)).perform(click());
            await(() -> !db.courseDao().getCoursesBySemesterSync(term.getId()).isEmpty());
            onView(withId(R.id.tv_course_name)).check(matches(withText("Math")));
            // Wait until the bottom sheet's exit transition no longer intercepts tab touches.
            InstrumentationRegistry.getInstrumentation().getUiAutomation().waitForIdle(350, 5000);
            for (int tab : new int[]{R.id.navigation_dashboard, R.id.navigation_notifications}) {
                onView(withId(R.id.navigation_home)).perform(click());
                onView(withId(R.id.grid)).check(matches(isDisplayed()));
                onView(withText("Math\nA203")).check(matches(isDisplayed()));
                onView(withId(tab)).perform(click());
            }
            onView(withId(R.id.navigation_home)).perform(click());
            onView(withId(R.id.grid)).check(matches(isDisplayed()));
        } finally {
            for (Semester term : db.semesterDao().getAllSemestersSync()) {
                if (name.equals(term.getName())) db.semesterDao().deleteById(term.getId());
            }
        }
    }
}

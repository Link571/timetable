package io.github.link571.timetable;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import androidx.core.view.OneShotPreDrawListener;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.util.PreferenceUtils;
import io.github.link571.timetable.ui.course.CourseEditDialogFragment;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.concurrent.atomic.AtomicInteger;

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
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
public class FirstRunNavigationTest {
    private static void await(java.util.function.BooleanSupplier ready) {
        long until = SystemClock.elapsedRealtime() + 5000;
        while (!ready.getAsBoolean() && SystemClock.elapsedRealtime() < until) SystemClock.sleep(50);
        assertTrue(ready.getAsBoolean());
    }

    // Espresso can return before a bottom sheet, fling or IME finishes moving.
    private static void awaitSettledWindow() {
        try {
            InstrumentationRegistry.getInstrumentation().getUiAutomation().waitForIdle(450, 5000);
        } catch (java.util.concurrent.TimeoutException timeout) {
            throw new AssertionError("Window did not settle", timeout);
        }
    }

    private static ActivityScenario<MainActivity> launchEditorHost() {
        // An explicit intent skips the launcher animation that consumes the first tap.
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        return ActivityScenario.launch(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Test public void tabsReuseCourseViewAndBackReturnsHome() {
        try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
            onView(withId(R.id.navigation_dashboard)).perform(click());
            android.view.View[] original = new android.view.View[1];
            scenario.onActivity(a -> original[0] = a.findViewById(R.id.search));
            onView(withId(R.id.navigation_notifications)).perform(click());
            onView(withId(R.id.navigation_dashboard)).perform(click());
            scenario.onActivity(a -> {
                assertTrue(original[0].isShown());
                org.junit.Assert.assertSame(original[0], a.findViewById(R.id.search));
                a.getOnBackPressedDispatcher().onBackPressed();
                assertTrue(!original[0].isShown());
                assertTrue(a.getSupportFragmentManager().getPrimaryNavigationFragment()
                        instanceof io.github.link571.timetable.ui.timetable.TimetableFragment);
            });
        }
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

    @Test public void undoSwipeStaysAboveNavigationAndRestoresCourse() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = AppDatabase.getInstance(context);
        assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        Semester term = new Semester();
        term.setName("Undo test");
        term.setStartDate(System.currentTimeMillis());
        term.setTotalWeeks(16);
        term.setActive(true);
        int id = (int) db.semesterDao().insert(term);
        try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
            Course course = new Course();
            course.setSemesterId(id);
            course.setName("跨文化交流与国际商务英语综合实践课程（第二学期）");
            course.setClassroom("A203");
            course.setDayOfWeek(1);
            course.setStartPeriod(1);
            course.setWeekPattern(java.util.Collections.singletonList(1));
            long courseId = db.courseDao().insert(course);
            onView(withId(R.id.navigation_dashboard)).perform(click());
            for (androidx.test.espresso.ViewAction swipe : new androidx.test.espresso.ViewAction[]{
                    androidx.test.espresso.action.ViewActions.swipeLeft(),
                    androidx.test.espresso.action.ViewActions.swipeRight()}) {
                onView(withId(R.id.tv_course_name)).check(matches(withText(course.getName()))).perform(swipe);
                await(() -> db.courseDao().getCoursesBySemesterSync(id).isEmpty());
                await(() -> {
                    java.util.concurrent.atomic.AtomicBoolean ready = new java.util.concurrent.atomic.AtomicBoolean();
                    scenario.onActivity(activity -> {
                        android.view.View action = activity.findViewById(com.google.android.material.R.id.snackbar_action);
                        ready.set(action != null && isCompletelyDisplayed().matches(action));
                    });
                    return ready.get();
                });
                onView(withId(com.google.android.material.R.id.snackbar_action))
                        .check(matches(isCompletelyDisplayed()))
                        .check((action, error) -> {
                            if (error != null) throw error;
                            android.graphics.Rect bounds = new android.graphics.Rect();
                            android.graphics.Rect bar = new android.graphics.Rect();
                            assertTrue(action.getGlobalVisibleRect(bounds));
                            assertTrue(action.getRootView().findViewById(R.id.bar_host).getGlobalVisibleRect(bar));
                            assertTrue(bounds.bottom <= bar.top);
                        }).perform(click());
                await(() -> db.courseDao().getCoursesBySemesterSync(id).size() == 1);
                assertEquals(courseId, db.courseDao().getCoursesBySemesterSync(id).get(0).getId());
                onView(withId(R.id.tv_course_name)).check(matches(withText(course.getName())));
            }
        } finally {
            db.semesterDao().deleteById(id);
        }
    }

    private static void awaitCourseCards(ActivityScenario<MainActivity> scenario, int count) {
        AtomicInteger visible = new AtomicInteger(-1);
        await(() -> {
            scenario.onActivity(activity -> {
                androidx.recyclerview.widget.RecyclerView list = activity.findViewById(R.id.rv_course_list);
                visible.set(list.hasPendingAdapterUpdates() || list.isAnimating()
                        ? -1 : list.getAdapter().getItemCount());
            });
            return visible.get() == count;
        });
    }

    @Test public void groupedCoursesFilterAndDeleteOneTime() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = AppDatabase.getInstance(context);
        assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        Semester term = new Semester();
        term.setName("示例学期");
        term.setStartDate(io.github.link571.timetable.util.DateUtils.getNearestMonday(System.currentTimeMillis()));
        term.setTotalWeeks(16);
        term.setActive(true);
        int id = (int)db.semesterDao().insert(term);
        try {
            String[] names = {"交通运输安全工程","城市公共交通运营与智能管理","智能优化算法"};
            String[] rooms = {"云文科E-101","云文科E-204","云文科E-301","云文科D-104","云文科E-105"};
            int[] days = {1,3,2,4,5};
            int[] starts = {1,5,3,5,7};
            for (int i=0; i<days.length; i++) {
                Course c = new Course();
                c.setName(names[i/2]);
                c.setTeacher(new String[]{"刘老师","向老师","官老师"}[i/2]);
                c.setSemesterId(id);
                c.setClassroom(rooms[i]);
                c.setColor(new int[]{0xff326be8,0xff119466,0xffe88532}[i/2]);
                c.setDayOfWeek(days[i]);
                c.setStartPeriod(starts[i]);
                c.setDuration(2);
                java.util.List<Integer> weeks = new java.util.ArrayList<>();
                for (int w=1;w<=16;w++) {
                    if ((i!=0 || w%2==0) && (i!=3 || w%2==1)) weeks.add(w);
                }
                c.setWeekPattern(weeks);
                db.courseDao().insert(c);
            }
            try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
                onView(withId(R.id.navigation_dashboard)).perform(click());
                awaitCourseCards(scenario,3);
                onView(withId(R.id.course_count)).check(matches(withText(context.getString(R.string.course_count,3))));
                onView(withId(R.id.search)).perform(replaceText("E-204"),closeSoftKeyboard());
                onView(withId(R.id.course_count)).check(matches(withText(context.getString(R.string.course_matches,1))));
                awaitCourseCards(scenario,1);
                onView(withId(R.id.slot_list)).check(matches(hasChildCount(2)));
                onView(withText("周三")).perform(click());
                onView(withId(R.id.et_classroom)).check(matches(withText(rooms[1])));
                onView(withId(R.id.btn_delete)).perform(click());
                onView(withId(android.R.id.button1)).perform(click());
                await(() -> db.courseDao().getCoursesBySemesterSync(id).size()==4);
                onView(withId(R.id.search)).perform(replaceText("E-101"),closeSoftKeyboard());
                awaitCourseCards(scenario,1);
                onView(withId(R.id.slot_list)).check(matches(hasChildCount(1)));
                onView(withText("周一")).check(matches(isDisplayed()));
            }
        } finally {
            db.semesterDao().deleteById(id);
        }
    }

    @Test public void extraSlotAndSpecialDate() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = AppDatabase.getInstance(context);
        assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        Semester term = new Semester();
        var style = context.getSharedPreferences("grid_style", Context.MODE_PRIVATE);
        assumeTrue(style.getAll().isEmpty());
        term.setName("Extra time");
        term.setStartDate(io.github.link571.timetable.util.DateUtils.getNearestMonday(System.currentTimeMillis()));
        term.setTotalWeeks(16);
        term.setActive(true);
        int id = (int) db.semesterDao().insert(term);
        term.setId(id);

        try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
            // Let the host window take focus before opening the modal editor.
            onView(withId(R.id.nav_view)).check(matches(isDisplayed()));
            scenario.onActivity(activity -> CourseEditDialogFragment.newInstance(null, 1, 2)
                    .showNow(activity.getSupportFragmentManager(), "add"));
            onView(withId(R.id.et_name)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(replaceText("Math"), closeSoftKeyboard());
            onView(withId(R.id.et_classroom)).perform(replaceText("A101"), closeSoftKeyboard());
            onView(withId(R.id.add_slot)).check((view,error) ->
                    view.requestRectangleOnScreen(new android.graphics.Rect(0,0,view.getWidth(),view.getHeight()),true));
            onView(withId(R.id.add_slot)).perform(click());
            onView(withText("确定")).perform(click());
            onView(withId(R.id.more_slots)).check(matches(hasChildCount(1)));
            onView(withId(R.id.btn_save)).perform(click());
            await(() -> db.courseDao().getCoursesBySemesterSync(id).size()==2);
            java.util.List<Course> rows = db.courseDao().getCoursesBySemesterSync(id);
            assertEquals(3,rows.get(0).getDayOfWeek()+rows.get(1).getDayOfWeek());
            assertEquals(rows.get(0).getName(),rows.get(1).getName());
            awaitSettledWindow();
            onView(withId(R.id.navigation_notifications)).perform(click());
            onView(withId(R.id.menu_special)).perform(click());
            onView(withText("＋  停课或连续放假")).perform(click());
            onView(withText("保存")).perform(click());
            await(() -> io.github.link571.timetable.util.SpecialDays.rules(db.semesterDao().getByIdSync(id)).size() == 1);
            onView(withText("关闭")).perform(click());
            onView(withId(R.id.menu_appearance)).perform(click());
            onView(withText("隐藏教室")).check(matches(isDisplayed()));
            onView(withText("隐藏教室")).perform(click());
            onView(withText("保存")).perform(click());
            assertTrue(style.getBoolean("hideRoom",false));
            onView(withId(R.id.navigation_home)).perform(click());
            onView(org.hamcrest.Matchers.allOf(isDescendantOfA(withId(R.id.header_row)),
                    withText(org.hamcrest.Matchers.containsString("停课")))).check(matches(isDisplayed()));
            onView(withId(R.id.navigation_notifications)).perform(click());
            onView(withId(R.id.menu_special)).perform(click());
            onView(withText(org.hamcrest.Matchers.startsWith("放假 ·"))).perform(click());
            onView(withText("删除")).perform(click());
            await(() -> io.github.link571.timetable.util.SpecialDays.rules(db.semesterDao().getByIdSync(id)).isEmpty());
        } finally {
            assertTrue(style.edit().clear().commit());
            db.semesterDao().deleteById(id);
        }
    }

    @Test public void periodRangeSavesAndReopens() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = AppDatabase.getInstance(context);
        assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        Semester term = new Semester();
        term.setName("Period test");
        term.setStartDate(System.currentTimeMillis());
        term.setTotalWeeks(16);
        term.setActive(true);
        int id = (int) db.semesterDao().insert(term);
        try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
            scenario.onActivity(activity -> CourseEditDialogFragment.newInstance(null, 3, 2)
                    .showNow(activity.getSupportFragmentManager(), "add"));
            onView(withId(R.id.et_name)).perform(replaceText("Math"), closeSoftKeyboard());
            onView(withId(R.id.et_classroom)).perform(replaceText("A101"), closeSoftKeyboard());
            onView(withId(R.id.start_grid)).check((view, error) -> {
                android.graphics.Rect bounds = new android.graphics.Rect(0, 0, view.getWidth(), view.getHeight());
                view.requestRectangleOnScreen(bounds, true);
                assertTrue(((android.view.ViewGroup) view).getChildAt(1).isSelected());
            });
            int last = PreferenceUtils.getTotalPeriodCount(context);
            onView(withContentDescription(org.hamcrest.Matchers.startsWith(
                    context.getString(R.string.period_start, last)))).perform(click());
            onView(withId(R.id.end_grid)).check(matches(hasChildCount(1)));
            onView(withContentDescription(org.hamcrest.Matchers.startsWith(
                    context.getString(R.string.period_start, 3)))).perform(click());
            onView(withId(R.id.end_grid)).check(matches(hasChildCount(4)));
            onView(withId(R.id.period_summary)).check((view, error) ->
                    view.requestRectangleOnScreen(new android.graphics.Rect(0, 0, view.getWidth(), view.getHeight()), true));
            onView(withContentDescription(org.hamcrest.Matchers.startsWith(
                    context.getString(R.string.period_end, 4)))).perform(click());
            String[] times = PreferenceUtils.getPeriodTimes(context);
            String clock = times[2].split("-")[0] + "–" + times[3].split("-")[1];
            onView(withId(R.id.period_summary)).check(matches(withText(org.hamcrest.Matchers.containsString(clock))));
            onView(withId(R.id.btn_save)).perform(click());
            await(() -> db.courseDao().getCoursesBySemesterSync(id).size() == 1);
            Course saved = db.courseDao().getCoursesBySemesterSync(id).get(0);
            assertEquals(3, saved.getDayOfWeek());
            assertEquals(3, saved.getStartPeriod());
            assertEquals(2, saved.getDuration());
            scenario.onActivity(activity -> CourseEditDialogFragment.newInstance(saved, 0, 0)
                    .showNow(activity.getSupportFragmentManager(), "edit"));
            onView(withId(R.id.period_summary)).check(matches(withText(org.hamcrest.Matchers.containsString(clock))));
        } finally {
            db.semesterDao().deleteById(id);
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
            AtomicInteger initialState = new AtomicInteger(-1);
            scenario.onActivity(activity -> activity.getSupportFragmentManager()
                    .registerFragmentLifecycleCallbacks(new FragmentManager.FragmentLifecycleCallbacks() {
                        @Override public void onFragmentStarted(FragmentManager manager, Fragment fragment) {
                            if (!(fragment instanceof CourseEditDialogFragment)) return;
                            CourseEditDialogFragment editor = (CourseEditDialogFragment) fragment;
                            BottomSheetDialog dialog = (BottomSheetDialog) editor.requireDialog();
                            OneShotPreDrawListener.add(editor.requireView(),
                                    () -> initialState.set(dialog.getBehavior().getState()));
                        }
                    }, true));
            onView(withId(R.id.fab_add_course)).perform(click());
            onView(withId(R.id.et_name)).perform(replaceText("Math"), closeSoftKeyboard());
            assertEquals(BottomSheetBehavior.STATE_EXPANDED, initialState.get());
            onView(withId(R.id.custom_week_group)).check(matches(hasChildCount(0)));
            // A second fast fling can intercept the tap while NestedScrollView is decelerating.
            var scroll = new androidx.test.espresso.action.GeneralSwipeAction(
                    androidx.test.espresso.action.Swipe.SLOW,
                    androidx.test.espresso.action.GeneralLocation.BOTTOM_CENTER,
                    androidx.test.espresso.action.GeneralLocation.TOP_CENTER,
                    androidx.test.espresso.action.Press.FINGER);
            onView(withId(R.id.course_form)).perform(scroll);
            awaitSettledWindow();
            onView(withId(R.id.btn_save)).check(matches(isEnabled()));
            onView(withId(R.id.chip_custom)).check((view,error) -> {
                if (error != null) throw error;
                view.requestRectangleOnScreen(new android.graphics.Rect(0,0,view.getWidth(),view.getHeight()),true);
            });
            awaitSettledWindow();
            onView(withId(R.id.chip_custom)).check(matches(isCompletelyDisplayed())).perform(click());
            onView(withId(R.id.custom_week_group)).check(matches(hasChildCount(term.getTotalWeeks())));
            onView(withId(R.id.chip_all)).perform(click());
            onView(withId(R.id.course_form)).perform(swipeUp());
            onView(withId(R.id.et_notes)).check(matches(isDisplayed()));
            onView(withId(R.id.et_notes)).perform(replaceText("Draft"), closeSoftKeyboard());
            onView(withId(R.id.course_form)).perform(swipeDown(), swipeDown());
            awaitSettledWindow();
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
        Course odd = new Course();
        odd.setSemesterId(id);
        odd.setDayOfWeek(1);
        odd.setStartPeriod(1);
        odd.setDuration(2);
        odd.setWeekPattern(java.util.Arrays.asList(1,3));
        odd.setClassroom("A101");
        odd.setName("OddWeek");
        db.courseDao().insert(odd);
        PreferenceUtils.setWeekMode(context, PreferenceUtils.WEEK_MODE_WEEKEND);
        try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
            java.util.concurrent.atomic.AtomicReference<android.view.View> original =
                    new java.util.concurrent.atomic.AtomicReference<>();
            onView(withText(org.hamcrest.Matchers.startsWith("OddWeek"))).check((v,e) -> {
                if (e != null) throw e;
                original.set(v);
                assertTrue(v.isLongClickable());
            });
            onView(withId(R.id.week_viewport)).perform(androidx.test.espresso.action.ViewActions.swipeLeft());
            onView(withId(R.id.tv_week_info)).check(matches(withText("第 2 周 ▾")));
            // The incoming week starts off-screen. Wait for it to be available for the reverse gesture.
            java.util.concurrent.atomic.AtomicBoolean centered = new java.util.concurrent.atomic.AtomicBoolean();
            await(() -> {
                scenario.onActivity(activity -> centered.set(
                        activity.findViewById(R.id.timetable_container).getTranslationX() == 0f));
                return centered.get();
            });
            onView(withContentDescription("周一第1节，添加课程")).check((v,e) -> {
                if (e != null) throw e;
                assertTrue(v == original.get() && !v.isLongClickable());
            });
            onView(withContentDescription("周一第2节，添加课程")).check(matches(isDisplayed()));
            onView(withId(R.id.week_viewport)).perform(androidx.test.espresso.action.ViewActions.swipeRight());
            onView(withId(R.id.tv_week_info)).check(matches(withText("第 1 周 ▾")));
            onView(withText(org.hamcrest.Matchers.startsWith("OddWeek"))).check((v,e) -> {
                if (e != null) throw e;
                assertTrue(v == original.get() && v.isLongClickable() && v.getContentDescription() == null);
            });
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
        assumeTrue(io.github.link571.timetable.util.PreferenceUtils.appearance(context,
                io.github.link571.timetable.util.PreferenceUtils.GLASS) != 0);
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
                android.view.View grid = activity.findViewById(R.id.grid);
                // MAX_VALUE overflows ScrollView's bounds check and scrolls past all content.
                scroll.scrollTo(0, grid.getHeight());
                assertTrue(!scroll.canScrollVertically(1));
                android.view.View bar = activity.findViewById(R.id.nav_view);
                int[] pos = new int[2];
                grid.getLocationOnScreen(pos);
                int bottom = pos[1] + grid.getHeight();
                bar.getLocationOnScreen(pos);
                assertTrue(grid.getHeight() > 0 && bottom > 0 && bottom <= pos[1]);
            });
            onView(withId(R.id.nav_view)).perform(androidx.test.espresso.action.ViewActions.swipeRight());
            onView(withId(R.id.settings_menu)).check(matches(isDisplayed()));
            onView(withId(R.id.nav_view)).perform(androidx.test.espresso.action.ViewActions.swipeLeft());
            onView(withId(R.id.grid)).check(matches(isDisplayed()));
        } finally {
            db.semesterDao().deleteById(id);
        }
    }

    // A newly visible settings panel can still have zero-sized controls on a busy runner.
    static void clickAfterLayout(ActivityScenario<MainActivity> scenario, int id) {
        var ready = new java.util.concurrent.atomic.AtomicBoolean();
        await(() -> {
            scenario.onActivity(activity -> {
                android.view.View view = activity.findViewById(id);
                ready.set(view != null && view.isLaidOut() && !view.isLayoutRequested()
                        && isDisplayingAtLeast(90).matches(view));
            });
            return ready.get();
        });
        onView(withId(id)).perform(click());
    }

    @Test public void semesterDateAndTransferWithoutExistingTerm() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeTrue(AppDatabase.getInstance(context).semesterDao().getAllSemestersSync().isEmpty());
        try (ActivityScenario<MainActivity> scenario = launchEditorHost()) {
            onView(withId(R.id.navigation_notifications)).perform(click());
            // The floating navigation bar overlaps the last entries on shorter screens.
            scenario.onActivity(a -> {
                android.widget.ScrollView menu = a.findViewById(R.id.menu_scroll);
                menu.scrollTo(0, menu.getChildAt(0).getHeight());
            });
            clickAfterLayout(scenario, R.id.menu_transfer);
            onView(withId(R.id.panel_transfer)).check(matches(isDisplayed()));
            onView(withId(R.id.action_import)).check(matches(isEnabled()));
            onView(withId(R.id.action_copy)).check(matches(org.hamcrest.Matchers.not(isEnabled())));
            onView(withId(R.id.action_export)).check(matches(org.hamcrest.Matchers.not(isEnabled())));
            if (!context.getResources().getBoolean(R.bool.settings_two_pane)) {
                clickAfterLayout(scenario, R.id.settings_back);
            }
            scenario.onActivity(a -> a.findViewById(R.id.menu_scroll).scrollTo(0, 0));
            clickAfterLayout(scenario, R.id.menu_semester);
            clickAfterLayout(scenario, R.id.btn_add_semester);
            onView(withId(R.id.name)).perform(replaceText("Draft"), closeSoftKeyboard());
            onView(withId(R.id.date)).perform(click());
            onView(withId(R.id.this_week)).perform(click());
            onView(withId(R.id.confirm_date)).perform(click());
            long monday = io.github.link571.timetable.util.DateUtils.getNearestMonday(System.currentTimeMillis());
            onView(withId(R.id.date_info)).check(matches(withText(
                    io.github.link571.timetable.util.DateUtils.formatMondayDate(monday))));
            onView(withId(R.id.name)).check(matches(withText("Draft")));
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
            awaitSettledWindow();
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
            // After saving a course, Back from a secondary page must stay in Settings.
            onView(withId(R.id.menu_reminder)).perform(click());
            androidx.test.espresso.Espresso.pressBack();
            onView(withId(R.id.navigation_notifications)).check(matches(isSelected()));
            onView(withId(R.id.settings_menu)).check(matches(isDisplayed()));
            onView(withId(R.id.navigation_home)).perform(click());
            onView(withId(R.id.grid)).check(matches(isDisplayed()));
        } finally {
            for (Semester term : db.semesterDao().getAllSemestersSync()) {
                if (name.equals(term.getName())) db.semesterDao().deleteById(term.getId());
            }
        }
    }
}

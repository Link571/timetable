package io.github.link571.timetable;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.ScrollView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.util.DateUtils;
import io.github.link571.timetable.util.PreferenceUtils;
import org.junit.*;
import static androidx.test.espresso.Espresso.*;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static io.github.link571.timetable.FirstRunNavigationTest.clickAfterLayout;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

public class BackAndEveningTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final AppDatabase db = AppDatabase.getInstance(context);
    private int id;

    @Before public void seed() {
        Assume.assumeTrue(db.semesterDao().getAllSemestersSync().isEmpty());
        Semester term = new Semester();
        term.setName("Evening");
        term.setTotalWeeks(18);
        term.setActive(true);
        term.setStartDate(DateUtils.getNearestMonday(System.currentTimeMillis()));
        id = (int) db.semesterDao().insert(term);
        Course course = new Course();
        course.setName("Night");
        course.setClassroom("B203");
        course.setSemesterId(id);
        course.setDayOfWeek(3);
        course.setWeekPattern(java.util.Collections.singletonList(1));
        course.setStartPeriod(11);
        course.setDuration(2);
        db.courseDao().insert(course);
    }

    @After public void cleanup() {
        if (id != 0) db.semesterDao().deleteById(id);
    }

    private ActivityScenario<MainActivity> launch() {
        return ActivityScenario.launch(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Test public void systemBackClosesSettingsDetailFirst() {
        try (var scenario = launch()) {
            onView(withId(R.id.navigation_notifications)).perform(click());
            for (int menu : new int[]{R.id.menu_semester, R.id.menu_week, R.id.menu_reminder, R.id.menu_theme,
                    R.id.menu_display, R.id.menu_font, R.id.menu_widgets, R.id.menu_transfer, R.id.menu_about}) {
                scenario.onActivity(a -> a.findViewById(menu).performClick());
                if (menu == R.id.menu_theme) scenario.recreate();
                onView(withId(R.id.detail_scroll)).check(matches(isDisplayed()));
                pressBack();
                onView(withId(R.id.navigation_notifications)).check(matches(isSelected()));
                onView(withId(R.id.settings_menu)).check(matches(isDisplayed()));
                if (context.getResources().getBoolean(R.bool.settings_two_pane))
                    onView(withId(R.id.panel_semester)).check(matches(isDisplayed()));
            }
            pressBack();
            onView(withId(R.id.navigation_home)).check(matches(isSelected()));
        }
    }

    @Test public void privacyPolicyOpensOfflineAndReturnsToAbout() {
        try (var scenario = launch()) {
            onView(withId(R.id.navigation_notifications)).perform(click());
            scenario.onActivity(a -> {
                ScrollView menu = a.findViewById(R.id.menu_scroll);
                menu.scrollTo(0, menu.getChildAt(0).getHeight());
            });
            clickAfterLayout(scenario, R.id.menu_about);
            clickAfterLayout(scenario, R.id.open_privacy);
            onView(withId(android.R.id.message)).inRoot(isDialog()).check((view, error) -> {
                if (error != null) throw error;
                CharSequence text = ((android.widget.TextView) view).getText();
                assertTrue(text.toString().contains("本机保存的数据"));
                assertTrue(text.toString().contains("私人背景图片"));
                assertTrue(text.toString().contains("删除数据"));
                assertFalse(text.toString().contains("| ---"));
                assertFalse(text.toString().contains("]("));
                assertTrue(((android.widget.TextView) view).getUrls().length > 0);
            });
            onView(withId(android.R.id.button1)).perform(click());
            onView(withId(R.id.open_privacy)).check(matches(isDisplayed()));
            clickAfterLayout(scenario, R.id.open_license);
            onView(withId(android.R.id.message)).inRoot(isDialog()).check(matches(withText(
                    org.hamcrest.Matchers.containsString("MIT License"))));
            pressBack();
            onView(withId(R.id.open_license)).check(matches(isDisplayed()));
        }
    }

    @Test public void eveningClearsBothBarStyles() {
        int original = PreferenceUtils.appearance(context, PreferenceUtils.BAR);
        try (var scenario = launch()) {
            for (int mode : new int[]{0,1}) {
                scenario.onActivity(a -> {
                    PreferenceUtils.setAppearance(a, PreferenceUtils.BAR, mode);
                    a.applyAppearance();
                });
                onView(withId(R.id.grid)).check(matches(isDisplayed()));
                scenario.onActivity(a -> {
                    ScrollView scroll = a.findViewById(R.id.period_scroll);
                    scroll.scrollTo(0, a.findViewById(R.id.grid).getHeight());
                });
                onView(withText("Night\nB203")).check(matches(isCompletelyDisplayed()));
                scenario.onActivity(a -> {
                    View bar = a.findViewById(R.id.nav_view);
                    View scroll = a.findViewById(R.id.period_scroll);
                    View grid = a.findViewById(R.id.grid);
                    int[] xy = new int[2];
                    bar.getLocationOnScreen(xy);
                    int top = xy[1];
                    grid.getLocationOnScreen(xy);
                    assertTrue("last row behind navigation",xy[1] + grid.getHeight() <= top);
                    if (a.getResources().getConfiguration().smallestScreenWidthDp >= 600
                            && a.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
                        scroll.getLocationOnScreen(xy);
                        int bottom = xy[1] + scroll.getHeight();
                        assertTrue("scroll bottom " + bottom + " > bar top " + top, bottom <= top);
                    }
                });
            }
            onView(withText("Night\nB203")).perform(click());
            onView(withId(R.id.tv_slot_title)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                    .check(matches(withText("周三 第11节")));
            pressBack();
        } finally {
            PreferenceUtils.setAppearance(context, PreferenceUtils.BAR, original);
        }
    }
}

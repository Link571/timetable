package io.github.link571.timetable.ui.timetable;

import io.github.link571.timetable.util.SpecialDays;
import io.github.link571.timetable.util.ScheduleRules;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.repository.TimetableRepository;
import io.github.link571.timetable.util.DateUtils;
import io.github.link571.timetable.util.WeekPatternUtils;
import io.github.link571.timetable.util.PreferenceUtils;

import java.util.ArrayList;
import java.util.List;

public class TimetableViewModel extends AndroidViewModel {

    private final TimetableRepository repository;
    private final MediatorLiveData<List<GridItem>> gridData = new MediatorLiveData<>();
    private final MutableLiveData<Integer> currentWeek = new MutableLiveData<>(1);
    private final MutableLiveData<String> weekInfo = new MutableLiveData<>("");
    private final MutableLiveData<String[]> headerDates = new MutableLiveData<>();

    private List<Course> visibleCourses = new ArrayList<>();
    private SpecialDays specialDays;

    String special(int week, int day) {
        return specialDays == null ? "" : specialDays.label(week,day);
    }

    private Semester activeSemester;
    private int lastLoadedSemesterId = -1;
    private List<Course> allCourses = new ArrayList<>();

    private LiveData<List<Course>> currentCoursesSource;

    public TimetableViewModel(@NonNull Application application) {
        super(application);
        repository = TimetableRepository.getInstance(application);

        rebuildGrid();

        LiveData<Semester> activeSemesterLiveData = repository.getActiveSemester();
        gridData.addSource(activeSemesterLiveData, semester -> {
            if (semester != null) {
                if (semester.getId() != lastLoadedSemesterId) {
                    activeSemester = semester;
                    if (currentCoursesSource != null) {
                        gridData.removeSource(currentCoursesSource);
                        currentCoursesSource = null;
                    }
                    // 首次加载或切换学期：根据日期自动计算当前周次
                    int autoWeek = calculateCurrentWeek(semester);
                    currentWeek.setValue(autoWeek);
                    allCourses = new ArrayList<>();
                    lastLoadedSemesterId = semester.getId();
                } else {
                    boolean changed = activeSemester.getStartDate() != semester.getStartDate()
                            || activeSemester.getTotalWeeks() != semester.getTotalWeeks();
                    activeSemester = semester;
                    if (changed) showToday();
                    else rebuildGrid();
                }
                if (currentCoursesSource == null) {
                    currentCoursesSource = repository.getCoursesBySemester(semester.getId());
                    gridData.addSource(currentCoursesSource, courses -> {
                        allCourses = courses != null ? courses : new ArrayList<>();
                        rebuildGrid();
                    });
                }
                return;
            }

            // 无活跃学期时返回空列表，清空状态
            activeSemester = null;
            if (currentCoursesSource != null) {
                gridData.removeSource(currentCoursesSource);
                currentCoursesSource = null;
            }
            lastLoadedSemesterId = -1;
            allCourses = new ArrayList<>();
            currentWeek.setValue(1);
            weekInfo.setValue("");
            rebuildGrid();
        });
    }

    int weekendCount() {
        int periods = PreferenceUtils.getTotalPeriodCount(getApplication());
        return ScheduleRules.activeWeekendCount(visibleCourses, currentWeek.getValue(), periods);
    }

    public LiveData<List<GridItem>> getGridData() { return gridData; }
    public LiveData<Integer> getCurrentWeek() { return currentWeek; }
    public LiveData<String> getWeekInfo() { return weekInfo; }
    public LiveData<String[]> getHeaderDates() { return headerDates; }

    /**
     * 获取当前激活学期的总周数，用于边界检查
     * @return 总周数，无激活学期时返回 0
     */
    public int getTotalWeeks() {
        return activeSemester != null ? activeSemester.getTotalWeeks() : 0;
    }

    /**
     * 从外部强制刷新课表网格（如设置页修改节次数后调用）
     */
    public void refreshGrid() {
        rebuildGrid();
    }

    public void nextWeek() { selectWeek(currentWeek.getValue() + 1); }
    public void prevWeek() { selectWeek(currentWeek.getValue() - 1); }
    public Semester semester() { return activeSemester; }

    public void selectWeek(int week) {
        if (week < 1 || week > getTotalWeeks()) return;
        currentWeek.setValue(week);
        rebuildGrid();
    }

    public void showToday() {
        if (activeSemester != null) selectWeek(calculateCurrentWeek(activeSemester));
    }

    /**
     * 根据当天日期和学期起始日自动计算当前周次，结果钳位在 [1, totalWeeks]
     */
    private int calculateCurrentWeek(Semester semester) {
        return DateUtils.calculateCurrentWeek(semester.getStartDate(), semester.getTotalWeeks());
    }

    private void rebuildGrid() {
        int week = currentWeek.getValue() != null ? currentWeek.getValue() : 1;

        if (activeSemester != null) {
            specialDays = SpecialDays.load(getApplication(), activeSemester);
            visibleCourses = specialDays.week(allCourses, week);
            visibleCourses = new ArrayList<>(visibleCourses);
            visibleCourses.sort(java.util.Comparator.comparingInt(Course::getStartPeriod));
            weekInfo.setValue("第 " + week + " 周 ▾");
            String[] dates = new String[8];
            for (int d = 1; d <= 7; d++) {
                dates[d] = special(week,d) + DateUtils.formatDateShort(activeSemester.getStartDate(), week, d);
            }
            headerDates.setValue(dates);
        } else {
            weekInfo.setValue("我的课表");
            headerDates.setValue(new String[8]);
        }

        int morningCount = PreferenceUtils.getMorningCount(getApplication());
        int afternoonCount = PreferenceUtils.getAfternoonCount(getApplication());
        int eveningCount = PreferenceUtils.getEveningCount(getApplication());
        int totalPeriods = morningCount + afternoonCount + eveningCount;

        List<GridItem> items = new ArrayList<>();
        java.util.Map<Integer, Integer> periodToIndex = new java.util.HashMap<>();

        for (int p = 1; p <= morningCount; p++) {
            periodToIndex.put(p, items.size());
            items.add(GridItem.period(p));
        }
        items.add(GridItem.breakRow("午休"));

        for (int p = morningCount + 1; p <= morningCount + afternoonCount; p++) {
            periodToIndex.put(p, items.size());
            items.add(GridItem.period(p));
        }
        items.add(GridItem.breakRow("晚修"));

        for (int p = morningCount + afternoonCount + 1; p <= totalPeriods; p++) {
            periodToIndex.put(p, items.size());
            items.add(GridItem.period(p));
        }

        boolean showOffWeek = PreferenceUtils.showOffWeek(getApplication());
        for (Course course : visibleCourses) {
            int day = course.getDayOfWeek();
            int start = course.getStartPeriod();
            if (!ScheduleRules.visible(course, week, getTotalWeeks(), totalPeriods, showOffWeek)) continue;
            for (int offset = 0; offset < course.getDuration(); offset++) {
                GridItem row = items.get(periodToIndex.get(start + offset));
                WeekPatternUtils.addToSlot(row.at(day), course, week, showOffWeek);
            }
        }

        gridData.setValue(items);
    }

    static boolean inProgress(Course c, String[] times, int now, int[] counts) {
        if (!ScheduleRules.validSpan(c.getStartPeriod(), c.getDuration(), times.length)) return false;
        int first = c.getStartPeriod() - 1;
        for (int i = first; i < first + c.getDuration(); i++) {
            int start = ScheduleRules.start(times[i]);
            int end = ScheduleRules.end(times[i]);
            if (start <= now && now < end) return true;
            if (now < start) {
                // Keep a short break within the same teaching block highlighted.
                return i > first && ScheduleRules.sectionEnd(counts, i - 1) > i
                        && start - ScheduleRules.end(times[i - 1]) <= ScheduleRules.BREAK_MINUTES;
            }
        }
        return false;
    }

    int today() {
        if (activeSemester == null || currentWeek.getValue() != DateUtils.teachingWeek(activeSemester)) return 0;
        return (java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7 + 1;
    }

    String summary() {
        if (activeSemester == null) return "设置开学日期和教学周数，开始安排课程";
        int day = today();
        java.util.Calendar now = java.util.Calendar.getInstance();
        int minute = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE);
        String[] times = PreferenceUtils.getPeriodTimes(getApplication());
        int[] counts = PreferenceUtils.getPeriodCounts(getApplication());
        if (day == 0) {
            int count = 0;
            for (Course c : visibleCourses)
                if (ScheduleRules.occurs(c, currentWeek.getValue(), times.length)) count++;
            int actual = DateUtils.teachingWeek(activeSemester);
            String label = actual != 0 ? "预览" : (now.getTimeInMillis() < activeSemester.getStartDate() ? "尚未开学" : "学期已结束");
            return label + "  ·  第 " + currentWeek.getValue() + " 周共 " + count + " 次课";
        }
        int week = currentWeek.getValue();
        List<Course> tomorrow = day == 7 && minute >= 18 * 60
                ? (week < getTotalWeeks() ? specialDays.week(allCourses, week + 1) : java.util.Collections.emptyList())
                : visibleCourses;
        return HomeSummary.describe(visibleCourses, tomorrow, week, day, times, counts, minute);
    }
}

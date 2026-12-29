package io.github.link571.timetable.repository;

import android.content.Context;

import androidx.lifecycle.LiveData;

import io.github.link571.timetable.R;
import io.github.link571.timetable.data.AppExecutors;
import io.github.link571.timetable.data.dao.CourseDao;
import io.github.link571.timetable.data.dao.SemesterDao;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.ui.widget.TimetableWidgetProvider;
import io.github.link571.timetable.util.NotificationHelper;
import io.github.link571.timetable.util.PreferenceUtils;

import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * 数据仓库层：封装 Course 和 Semester 的所有数据操作
 * 使用单例模式 + 全局线程池，避免重复创建 Executor 实例
 *
 * 获取实例：
 * <pre>{@code
 *   TimetableRepository repo = TimetableRepository.getInstance(context);
 * }</pre>
 */
public class TimetableRepository {

    private static volatile TimetableRepository INSTANCE;

    private final Context appContext;
    private final AppDatabase db;
    private final CourseDao courseDao;
    private final SemesterDao semesterDao;
    private final ExecutorService executor;

    private TimetableRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.db = AppDatabase.getInstance(appContext);
        this.courseDao = db.courseDao();
        this.semesterDao = db.semesterDao();
        this.executor = AppExecutors.getInstance().diskIO();
    }

    /** 获取全局唯一实例 */
    public static TimetableRepository getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (TimetableRepository.class) {
                if (INSTANCE == null) {
                    INSTANCE = new TimetableRepository(context.getApplicationContext());
                }
            }
        }
        return INSTANCE;
    }

    // --- Semester operations ---

    // Share Room observers while both tabs display the same semester.
    private LiveData<Semester> activeTerm;
    private LiveData<List<Course>> termCourses;
    private int termId;

    @androidx.annotation.MainThread
    public LiveData<Semester> getActiveSemester() {
        if (activeTerm == null || !activeTerm.hasActiveObservers()) activeTerm =
                androidx.lifecycle.Transformations.map(semesterDao.getActiveSemester(), term -> {
                    PreferenceUtils.cacheActive(appContext, term);
                    return term;
                });
        return activeTerm;
    }

    public Semester getActiveSemesterSync() {
        return semesterDao.getActiveSemesterSync();
    }

    public LiveData<List<Semester>> getAllSemesters() {
        return semesterDao.getAllSemesters();
    }

    public void createActiveSemester(Semester semester, int[] counts, String[] times) {
        executor.execute(() -> {
            db.runInTransaction(() -> {
                semesterDao.deactivateAll();
                semester.setActive(true);
                semester.scheduleJson = PreferenceUtils.snapshot(counts, times);
                semesterDao.insert(semester);
            });
            afterScheduleAffectingChange();
        });
    }

    public void activateSemester(int semesterId) {
        executor.execute(() -> {
            db.runInTransaction(() -> {
                semesterDao.deactivateAll();
                semesterDao.activate(semesterId);
            });
            afterScheduleAffectingChange();
        });
    }

    public void setCurrentWeek(int semesterId, int week) {
        executor.execute(() -> {
            semesterDao.setCurrentWeek(semesterId, week);
            updateWidgets();
        });
    }

    public void updateSemester(Semester semester) {
        executor.execute(() -> {
            semesterDao.update(semester);
            afterScheduleAffectingChange();
        });
    }

    public void deleteSemester(int semesterId) {
        executor.execute(() -> {
            db.runInTransaction(() -> {
                courseDao.deleteAllBySemester(semesterId);
                semesterDao.deleteById(semesterId);
                if (semesterDao.getActiveSemesterSync() == null) {
                    List<Semester> remaining = semesterDao.getAllSemestersSync();
                    if (!remaining.isEmpty()) semesterDao.activate(remaining.get(0).getId());
                }
            });
            afterScheduleAffectingChange();
        });
    }

    // --- Course operations ---

    @androidx.annotation.MainThread
    public LiveData<List<Course>> getCoursesBySemester(int semesterId) {
        if (termCourses == null || termId != semesterId || !termCourses.hasActiveObservers()) {
            termId = semesterId;
            termCourses = courseDao.getCoursesBySemester(semesterId);
        }
        return termCourses;
    }

    public List<Course> getCoursesBySemesterSync(int semesterId) {
        return courseDao.getCoursesBySemesterSync(semesterId);
    }

    public List<Course> getCoursesBySemesterAndDaySync(int semesterId, int dayOfWeek) {
        return courseDao.getCoursesBySemesterAndDaySync(semesterId, dayOfWeek);
    }

    public LiveData<Course> getCourseById(int courseId) {
        return courseDao.getCourseById(courseId);
    }

    private void removeOccurrence(int id, int week) {
        Course source = courseDao.getCourseByIdSync(id);
        if (source == null || !source.getWeekPattern().remove(Integer.valueOf(week)))
            throw new IllegalStateException("Course has changed");
        if (source.getWeekPattern().isEmpty()) courseDao.delete(source);
        else courseDao.update(source);
    }

    public void skipWeek(int id, int week) {
        executor.execute(() -> {
            try {
                db.runInTransaction(() -> removeOccurrence(id, week));
                afterScheduleAffectingChange();
            } catch (IllegalStateException stale) {
                android.util.Log.w("Timetable", "Occurrence already removed", stale);
            }
        });
    }

    public void saveCourse(Course draft, List<Course> extras, int occurrence, androidx.core.util.Consumer<Boolean> result) {
        executor.execute(() -> {
            boolean saved = false;
            try {
                Semester active = semesterDao.getActiveSemesterSync();
                if (active != null && active.getId() == draft.getSemesterId()) {
                    if (occurrence > 0) {
                        db.runInTransaction(() -> {
                            removeOccurrence(draft.getId(), occurrence);
                            draft.setId(0);
                            courseDao.insert(draft);
                        });
                    } else {
                        db.runInTransaction(() -> {
                            if (draft.getId() == 0) courseDao.insert(draft);
                            else courseDao.update(draft);
                            for (Course slot : extras) courseDao.insert(slot);
                        });
                    }
                    saved = true;
                }
            } catch (RuntimeException error) {
                android.util.Log.e("Timetable", "Could not save course", error);
            }
            boolean success = saved;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> result.accept(success));
            if (saved) afterScheduleAffectingChange();
        });
    }

    public void insertCourse(Course course) {
        executor.execute(() -> {
            long id = courseDao.insert(course);
            course.setId((int) id);
            afterScheduleAffectingChange();
        });
    }

    public void updateCourse(Course course) {
        executor.execute(() -> {
            courseDao.update(course);
            afterScheduleAffectingChange();
        });
    }

    public void deleteCourse(Course course) {
        executor.execute(() -> {
            courseDao.delete(course);
            afterScheduleAffectingChange();
        });
    }

    public void deleteCourseById(int courseId) {
        executor.execute(() -> {
            courseDao.deleteById(courseId);
            afterScheduleAffectingChange();
        });
    }

    public void rescheduleReminders() {
        executor.execute(this::rescheduleRemindersSync);
    }

    public void cancelReminders() {
        rescheduleReminders();
    }

    public void saveSchedule(int id, String json) {
        executor.execute(() -> {
            if (semesterDao.updateSchedule(id, json) == 1) afterScheduleAffectingChange();
        });
    }

    public void saveSpecialDays(int id, String json) {
        executor.execute(() -> {
            if (semesterDao.updateSpecialDays(id, json) == 1) afterScheduleAffectingChange();
        });
    }

    public void refreshSchedule() {
        executor.execute(this::afterScheduleAffectingChange);
    }

    private void afterScheduleAffectingChange() {
        rescheduleRemindersSync();
        updateWidgets();
    }

    private void rescheduleRemindersSync() {
        handleAlarm(0L);
    }

    // Temporary expansion is scoped to one semester and never changes the saved display preference.


    private final androidx.lifecycle.MutableLiveData<Long> nextTrigger = new androidx.lifecycle.MutableLiveData<>();

    public LiveData<Long> nextReminder() { return nextTrigger; }

    public void handleAlarm(long firedAt) {
        Semester semester = semesterDao.getActiveSemesterSync();
        PreferenceUtils.cacheActive(appContext, semester);
        List<Course> courses = semester == null ? java.util.Collections.emptyList()
                : courseDao.getCoursesBySemesterSync(semester.getId());
        nextTrigger.postValue(NotificationHelper.scheduleNext(appContext, semester, courses, firedAt));
    }

    private void updateWidgets() {
        TimetableWidgetProvider.refreshAll(appContext);
    }
}

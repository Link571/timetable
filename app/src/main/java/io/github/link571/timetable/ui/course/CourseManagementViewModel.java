package io.github.link571.timetable.ui.course;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.repository.TimetableRepository;

import java.util.List;

public class CourseManagementViewModel extends AndroidViewModel {

    private final TimetableRepository repository;
    private final MediatorLiveData<List<CourseGroup>> groups = new MediatorLiveData<>();
    private LiveData<List<Course>> currentCoursesSource;

    private int generation;
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());

    public CourseManagementViewModel(@NonNull Application application) {
        super(application);
        repository = TimetableRepository.getInstance(application);
        groups.addSource(repository.getActiveSemester(), semester -> {
            LiveData<List<Course>> source = semester == null ? null
                    : repository.getCoursesBySemester(semester.getId());
            if (source != null && source == currentCoursesSource) return;
            if (currentCoursesSource != null) groups.removeSource(currentCoursesSource);
            generation++;
            currentCoursesSource = source;
            groups.setValue(java.util.Collections.emptyList());
            if (source != null) groups.addSource(source, this::groupCourses);
        });
    }

    private void groupCourses(List<Course> courses) {
        int request = ++generation;
        // A later import or semester switch supersedes any unfinished result.
        io.github.link571.timetable.data.AppExecutors.getInstance().diskIO().execute(() -> {
            List<CourseGroup> result = CourseGroup.group(courses);
            main.post(() -> {
                if (request == generation) groups.setValue(result);
            });
        });
    }

    @Override protected void onCleared() {
        generation++;
    }

    LiveData<List<CourseGroup>> getGroups() { return groups; }

    public LiveData<Semester> getActiveSemester() { return repository.getActiveSemester(); }

    public void restore(Course course) { repository.insertCourse(course); }

    public void deleteCourse(Course course) {
        repository.deleteCourse(course);
    }
}

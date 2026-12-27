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
    private final MediatorLiveData<List<Course>> allCourses = new MediatorLiveData<>();
    private LiveData<List<Course>> currentCoursesSource;

    public CourseManagementViewModel(@NonNull Application application) {
        super(application);
        repository = TimetableRepository.getInstance(application);

        allCourses.addSource(repository.getActiveSemester(), semester -> {
            if (semester != null) {
                if (currentCoursesSource != null) {
                    allCourses.removeSource(currentCoursesSource);
                }
                currentCoursesSource = repository.getCoursesBySemester(semester.getId());
                allCourses.addSource(currentCoursesSource, courses -> {
                    allCourses.postValue(courses);
                });
            } else {
                if (currentCoursesSource != null) allCourses.removeSource(currentCoursesSource);
                currentCoursesSource = null;
                allCourses.setValue(new java.util.ArrayList<>());
            }
        });
    }

    public LiveData<List<Course>> getAllCourses() { return allCourses; }

    public LiveData<Semester> getActiveSemester() { return repository.getActiveSemester(); }

    public void restore(Course course) { repository.insertCourse(course); }

    public void deleteCourse(Course course) {
        repository.deleteCourse(course);
    }
}

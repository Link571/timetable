package io.github.link571.timetable.ui.settings;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import io.github.link571.timetable.BuildConfig;

import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.repository.TimetableRepository;

import java.util.List;

public class SettingsViewModel extends AndroidViewModel {

    private final TimetableRepository repository;
    private final MutableLiveData<GitHubRelease> update = new MutableLiveData<>();

    LiveData<GitHubRelease> getUpdate() { return update; }

    void checkUpdates() {
        GitHubRelease previous = update.getValue();
        if (previous != null && previous.status == GitHubRelease.Status.CHECKING) return;
        update.setValue(new GitHubRelease(GitHubRelease.Status.CHECKING, null));
        new Thread(() -> update.postValue(GitHubRelease.latest(BuildConfig.VERSION_NAME)),
                "GitHubReleaseCheck").start();
    }

    public SettingsViewModel(@NonNull Application application) {
        super(application);
        repository = TimetableRepository.getInstance(application);
    }

    public LiveData<Semester> getActiveSemester() { return repository.getActiveSemester(); }
    public LiveData<List<Semester>> getAllSemesters() { return repository.getAllSemesters(); }

    public void activateSemester(int semesterId) { repository.activateSemester(semesterId); }
    public void setCurrentWeek(int semesterId, int week) { repository.setCurrentWeek(semesterId, week); }

    public void addSemester(Semester semester, int[] counts, String[] times) {
        repository.createActiveSemester(semester, counts, times);
    }

    public void updateSemester(Semester semester) {
        repository.updateSemester(semester);
    }

    public void deleteSemester(int semesterId) {
        repository.deleteSemester(semesterId);
    }

    LiveData<Long> nextReminder() { return repository.nextReminder(); }

    public void rescheduleReminders() {
        repository.rescheduleReminders();
    }

    public void cancelReminders() {
        repository.cancelReminders();
    }
}

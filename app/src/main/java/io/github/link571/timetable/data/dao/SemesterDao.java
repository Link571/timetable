package io.github.link571.timetable.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import io.github.link571.timetable.data.model.Semester;
import java.util.List;

@Dao
public interface SemesterDao {

    @Query("SELECT * FROM semester WHERE isActive = 1 LIMIT 1")
    LiveData<Semester> getActiveSemester();

    @Query("SELECT * FROM semester WHERE isActive = 1 LIMIT 1")
    Semester getActiveSemesterSync();

    @Query("SELECT * FROM semester ORDER BY startDate DESC")
    LiveData<List<Semester>> getAllSemesters();

    @Query("SELECT * FROM semester ORDER BY startDate DESC")
    List<Semester> getAllSemestersSync();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(Semester semester);

    @Query("UPDATE semester SET name=:name, startDate=:start, totalWeeks=:weeks, currentWeek=:week WHERE id=:id")
    void updateDetails(int id, String name, long start, int weeks, int week);

    default void update(Semester term) {
        updateDetails(term.getId(), term.getName(), term.getStartDate(), term.getTotalWeeks(), term.getCurrentWeek());
    }

    @Query("UPDATE semester SET scheduleJson=:json WHERE id=:id")
    int updateSchedule(int id, String json);

    @Query("UPDATE semester SET specialDaysJson=:json WHERE id=:id")
    int updateSpecialDays(int id, String json);

    @Query("UPDATE semester SET isActive = 0")
    void deactivateAll();

    @Query("UPDATE semester SET isActive = 1 WHERE id = :semesterId")
    void activate(int semesterId);

    @Query("UPDATE semester SET currentWeek = :week WHERE id = :semesterId")
    void setCurrentWeek(int semesterId, int week);

    @Query("SELECT * FROM semester WHERE id = :semesterId")
    Semester getByIdSync(int semesterId);

    @Query("DELETE FROM semester WHERE id = :semesterId")
    void deleteById(int semesterId);
}

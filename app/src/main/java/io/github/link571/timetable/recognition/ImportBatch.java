package io.github.link571.timetable.recognition;

import android.content.Context;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.repository.TimetableRepository;
import io.github.link571.timetable.util.PreferenceUtils;
import java.util.*;

/** One undo token, retained only while the import result screen is open. */
final class ImportBatch {
    final Semester term;
    private final boolean created;
    private final int previous;
    private final List<Course> before = new ArrayList<>(), after = new ArrayList<>();
    private final Set<Integer> inserted = new HashSet<>();
    boolean expanded;

    ImportBatch(AppDatabase db, int id, boolean created, Semester previous, ImportPlan plan) {
        this.created=created;
        this.previous=previous==null ? 0 : previous.getId();
        term=db.semesterDao().getByIdSync(id);
        Set<Integer> original = new HashSet<>(), updated = new HashSet<>();
        for (Course c : plan.updates) updated.add(c.getId());
        for (Course c : plan.baseline) {
            original.add(c.getId());
            if (updated.contains(c.getId()) || plan.removals.contains(c)) before.add(c);
        }
        for (Course c : db.courseDao().getCoursesBySemesterSync(id)) {
            if (!original.contains(c.getId())) inserted.add(c.getId());
            if (inserted.contains(c.getId()) || updated.contains(c.getId())) after.add(c);
        }
    }

    static boolean sameTerm(Semester a, Semester b) {
        return b!=null && a.getId()==b.getId() && a.getTotalWeeks()==b.getTotalWeeks()
                && a.getStartDate()==b.getStartDate() && Objects.equals(a.getName(),b.getName())
                && Objects.equals(a.scheduleJson,b.scheduleJson) && Objects.equals(a.specialDaysJson,b.specialDaysJson);
    }

    void undo(Context context) {
        AppDatabase db=AppDatabase.getInstance(context);
        db.runInTransaction(() -> {
            int id=term.getId();
            Semester active=db.semesterDao().getActiveSemesterSync();
            IllegalArgumentException changed=new IllegalArgumentException("导入后数据已变化，为保护修改，未执行撤销");
            if (!sameTerm(term,active) || (previous!=0 && db.semesterDao().getByIdSync(previous)==null)) throw changed;
            Set<Integer> affected=new HashSet<>(inserted);
            for (Course c : before) affected.add(c.getId());
            List<Course> current=db.courseDao().getCoursesBySemesterSync(id);
            if (!created) current.removeIf(c -> !affected.contains(c.getId()));
            if (!ImportPlan.sameRows(after,current)) throw changed;
            if (created) db.semesterDao().deleteById(id);
            else {
                for (int key : inserted) db.courseDao().deleteById(key);
                for (Course c : before) {
                    Course now=db.courseDao().getCourseByIdSync(c.getId());
                    if (now==null) db.courseDao().insert(c);
                    else if (now.getSemesterId()==id) db.courseDao().update(c);
                    else throw changed;
                }
            }
            if (previous!=id) {
                db.semesterDao().deactivateAll();
                if (previous!=0) db.semesterDao().activate(previous);
            }
        });
        if (expanded && PreferenceUtils.getWeekMode(context)==PreferenceUtils.WEEK_MODE_SMART)
            PreferenceUtils.setWeekMode(context,PreferenceUtils.WEEK_MODE_NORMAL);
        PreferenceUtils.cacheActive(context,db.semesterDao().getActiveSemesterSync());
        TimetableRepository.getInstance(context).refreshSchedule();
    }
}

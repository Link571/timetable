package io.github.link571.timetable.recognition;

import android.content.Context;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.repository.TimetableRepository;
import io.github.link571.timetable.util.ColorUtils;
import io.github.link571.timetable.util.PreferenceUtils;
import io.github.link571.timetable.util.WeekPatternUtils;
import java.util.*;

final class ImportPlan {
    final List<Course> additions = new ArrayList<>();
    final List<String> conflicts = new ArrayList<>();
    int duplicates;

    static boolean duplicate(Course a, Course b) {
        return a.getDayOfWeek()==b.getDayOfWeek() && a.getStartPeriod()==b.getStartPeriod()
                && a.getDuration()==b.getDuration() && a.getName().equals(b.getName())
                && a.getClassroom().equals(b.getClassroom())
                && Objects.toString(a.getTeacher(),"").equals(Objects.toString(b.getTeacher(),""))
                && new HashSet<>(a.getWeekPattern()).equals(new HashSet<>(b.getWeekPattern()));
    }

    static boolean overlap(Course a, Course b) {
        return io.github.link571.timetable.util.ScheduleRules.overlaps(a, b);
    }

    final List<Course> updates = new ArrayList<>();
    final List<Course> removals = new ArrayList<>();
    final List<Course> baseline = new ArrayList<>();
    private int periodCount;

    int changes() { return additions.size()+updates.size()+removals.size(); }

    String summary() {
        return "新增 "+additions.size()+" 条 · 更新 "+updates.size()+" 条 · 移除 "+removals.size()+" 条";
    }

    static ImportPlan prepare(List<Draft> rows, int weeks, int periods, List<Course> existing) {
        return new ImportReview(rows, weeks, periods, existing, false).plan();
    }

    static ImportPlan build(ImportReview review) {
        ImportPlan plan = new ImportPlan();
        plan.periodCount = review.periods;
        plan.baseline.addAll(review.existing);
        plan.duplicates = review.duplicates;
        List<Course> all = new ArrayList<>();
        for (Course row : review.existing) {
            if (review.remove.contains(row)) plan.removals.add(row);
            else if (!review.used(row)) all.add(row);
        }
        for (ImportReview.Change change : review.changes) {
            if (change.skip || change.original == null) continue;
            Course old = change.original, c = change.incoming.copy();
            c.setId(old.getId());
            c.setSemesterId(old.getSemesterId());
            c.setNotes(old.getNotes());
            c.setColor(old.getColor());
            plan.check(c, all, review.weeks);
            plan.updates.add(c);
            all.add(c);
        }
        for (ImportReview.Change change : review.changes) {
            if (change.skip || change.original != null) continue;
            Course c = change.incoming.copy();
            plan.check(c, all, review.weeks);
            c.setColor(ColorUtils.subjectColor(c, all));
            plan.additions.add(c);
            all.add(c);
        }
        return plan;
    }

    private void check(Course c, List<Course> all, int weeks) {
        for (Course old : all) if (overlap(c,old)) {
            if (conflicts.size()>=200) throw new IllegalArgumentException("冲突过多，请减少选择或分批导入");
            List<Integer> shared = new ArrayList<>(c.getWeekPattern());
            shared.retainAll(old.getWeekPattern());
            conflicts.add(WeekPatternUtils.getDayName(c.getDayOfWeek())+" 第"+Math.max(c.getStartPeriod(),old.getStartPeriod())+
                    "节 · "+WeekPatternUtils.formatForDisplay(shared,weeks)+"\n"+c.getName()+" / "+old.getName());
        }
    }

    static boolean sameRows(List<Course> expected, List<Course> actual) {
        if (expected.size()!=actual.size()) return false;
        Map<Integer,Course> rows = new HashMap<>();
        for (Course c : actual) rows.put(c.getId(), c);
        for (Course c : expected) {
            Course row = rows.get(c.getId());
            if (row == null || !duplicate(c,row) || row.getColor()!=c.getColor()
                    || row.getSemesterId()!=c.getSemesterId() || !Objects.equals(row.getNotes(),c.getNotes())) return false;
        }
        return true;
    }

    ImportBatch save(Context context, Semester target) {
        AppDatabase db = AppDatabase.getInstance(context);
        int oldId = target.getId();
        ImportBatch batch = db.runInTransaction(() -> {
            Semester actual = oldId==0 ? null : db.semesterDao().getByIdSync(oldId);
            if (changes()==0 || (oldId!=0 && !ImportBatch.sameTerm(target,actual))
                    || !sameRows(baseline, db.courseDao().getCoursesBySemesterSync(oldId))
                    || periodCount!=PreferenceUtils.periodCountFor(context,oldId))
                throw new IllegalArgumentException("课表或作息已变化，请返回重新核对");
            Semester previous = db.semesterDao().getActiveSemesterSync();
            db.semesterDao().deactivateAll();
            int id = oldId;
            if (oldId==0) {
                target.setActive(true);
                target.scheduleJson=PreferenceUtils.snapshot(PreferenceUtils.getPeriodCounts(context),
                        PreferenceUtils.getPeriodTimes(context));
                id=(int)db.semesterDao().insert(target);
            } else db.semesterDao().activate(oldId);
            for (Course c : removals) db.courseDao().delete(c);
            for (Course c : updates) db.courseDao().update(c);
            for (Course c : additions) {
                Course copy = c.copy();
                copy.setSemesterId(id);
                db.courseDao().insert(copy);
            }
            return new ImportBatch(db, id, oldId==0, previous, this);
        });
        PreferenceUtils.cacheActive(context,batch.term);
        TimetableRepository.getInstance(context).refreshSchedule();
        return batch;
    }
}

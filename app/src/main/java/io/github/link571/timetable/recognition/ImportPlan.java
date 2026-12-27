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
        return a.getDayOfWeek()==b.getDayOfWeek()
                && a.getStartPeriod()<b.getStartPeriod()+b.getDuration()
                && b.getStartPeriod()<a.getStartPeriod()+a.getDuration()
                && !Collections.disjoint(a.getWeekPattern(), b.getWeekPattern());
    }

    static ImportPlan prepare(List<Draft> rows, int weeks, int periods, List<Course> existing) {
        ImportPlan plan=new ImportPlan();
        List<Course> all=new ArrayList<>(existing);
        for(Draft d:rows) {
            if(!d.selected) continue;
            String problem=d.problem(weeks,periods);
            if(!problem.isEmpty()) throw new IllegalArgumentException(d.name+" · "+problem);
            Course c=d.course(weeks);
            if(all.stream().anyMatch(old->duplicate(c,old))) {
                plan.duplicates++;
                continue;
            }
            for(Course old:all) if(overlap(c,old)) {
                if(plan.conflicts.size()>=200) throw new IllegalArgumentException("冲突过多，请减少选择或分批导入");
                List<Integer> shared=new ArrayList<>(c.getWeekPattern());
                shared.retainAll(old.getWeekPattern());
                plan.conflicts.add(WeekPatternUtils.getDayName(d.day)+" 第"+Math.max(d.start,old.getStartPeriod())+
                        "节 · "+WeekPatternUtils.formatForDisplay(shared,weeks)+"\n"+d.name+" / "+old.getName());
            }
            c.setColor(ColorUtils.autoAssignColor(all));
            all.add(c);
            plan.additions.add(c);
        }
        return plan;
    }

    void save(Context context, Semester target, List<Draft> drafts) {
        AppDatabase db=AppDatabase.getInstance(context);
        int oldId=target.getId();
        int[] counts=PreferenceUtils.getPeriodCounts(context);
        String[] times=PreferenceUtils.getPeriodTimes(context);
        int id=db.runInTransaction(()->{
            if(oldId!=0) {
                Semester actual=db.semesterDao().getByIdSync(oldId);
                if(actual==null || actual.getTotalWeeks()!=target.getTotalWeeks()
                        || actual.getStartDate()!=target.getStartDate()) throw new IllegalStateException();
            }
            ImportPlan fresh=prepare(drafts,target.getTotalWeeks(),PreferenceUtils.periodCountFor(context,oldId),
                    db.courseDao().getCoursesBySemesterSync(oldId));
            if(fresh.additions.isEmpty() || fresh.duplicates!=duplicates || !fresh.conflicts.equals(conflicts))
                throw new IllegalStateException();
            db.semesterDao().deactivateAll();
            int targetId=oldId;
            if(oldId==0) {
                target.setActive(true);
                targetId=(int)db.semesterDao().insert(target);
            } else db.semesterDao().activate(oldId);
            for(Course c:fresh.additions) {
                c.setSemesterId(targetId);
                db.courseDao().insert(c);
            }
            return targetId;
        });
        PreferenceUtils.selectSchedule(context,id,oldId==0?counts:null,oldId==0?times:null);
        TimetableRepository.getInstance(context).refreshSchedule();
    }
}

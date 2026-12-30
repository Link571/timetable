package io.github.link571.timetable.recognition;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.util.ColorUtils;
import java.util.*;

/** Match exact rows first. Similar rows are suggestions, never authorization to overwrite. */
final class ImportReview {
    static final class Change {
        final Course incoming;
        final List<Course> candidates = new ArrayList<>();
        Course original;
        boolean skip;
        Change(Course row) { incoming = row; }
    }

    final int weeks, periods;
    final List<Course> existing;
    final List<Course> unchanged = new ArrayList<>();
    final List<Course> unmatched;
    final List<Change> changes = new ArrayList<>();
    final Set<Course> remove = new HashSet<>();
    int duplicates;

    ImportReview(List<Draft> rows, int weeks, int periods, List<Course> existing, boolean update) {
        this.weeks = weeks;
        this.periods = periods;
        this.existing = existing;
        unmatched = new ArrayList<>(existing);
        for (Draft d : rows) {
            if (!d.selected) continue;
            String problem=d.problem(weeks,periods);
            if (!problem.isEmpty()) throw new IllegalArgumentException(d.name+" · "+problem);
            Course c = d.course(weeks);
            Course match = null;
            for (Course old : unmatched) if (ImportPlan.duplicate(c,old)) { match=old; break; }
            if (match!=null) {
                unmatched.remove(match);
                unchanged.add(match);
                duplicates++;
            } else if (unchanged.stream().anyMatch(old -> ImportPlan.duplicate(c,old))
                    || changes.stream().anyMatch(item -> ImportPlan.duplicate(c,item.incoming))) duplicates++;
            else changes.add(new Change(c));
        }
        if (!update) return;
        for (Change item : changes) {
            for (Course old : unmatched) {
                if (old.getName().trim().equals(item.incoming.getName())
                        || (old.getDayOfWeek()==item.incoming.getDayOfWeek()
                        && old.getStartPeriod()==item.incoming.getStartPeriod()
                        && old.getClassroom().equals(item.incoming.getClassroom()))) item.candidates.add(old);
            }
            item.candidates.sort(Comparator.comparingInt(c -> ColorUtils.sameSubject(item.incoming,c) ? 0 : 1));
            item.skip = !item.candidates.isEmpty();
        }
    }

    boolean used(Course row) {
        for (Change change : changes) if (change.original == row) return true;
        return false;
    }

    void choose(Change change, Course original, boolean skip) {
        if (original!=null && (skip || !change.candidates.contains(original)
                || (change.original!=original && used(original)))) throw new IllegalArgumentException("原时段已被选择");
        change.skip=skip;
        change.original=original;
        remove.remove(original);
    }

    ImportPlan plan() { return ImportPlan.build(this); }
}

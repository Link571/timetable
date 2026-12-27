package io.github.link571.timetable.repository;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.util.ScheduleRules;
import io.github.link571.timetable.util.WeekPatternUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Read-only applicability check. Each affected row is listed once, even in a crowded slot. */
public final class ArchiveReview {
    public static final class Issue {
        public final Course course;
        public final List<Integer> outside = new ArrayList<>();
        public final boolean invalidSpan;
        final TreeSet<Integer> conflicts = new TreeSet<>();
        Course other;

        Issue(Course course, int weeks, int periods) {
            this.course = course;
            invalidSpan = !ScheduleRules.validSpan(course.getStartPeriod(), course.getDuration(), periods);
            if (!ScheduleRules.validWeeks(course.getWeekPattern(), weeks)) {
                for (int w : course.getWeekPattern()) if (w > weeks || w < 1) outside.add(w);
            }
        }

        @Override public String toString() {
            int first = course.getStartPeriod(), last = first + course.getDuration() - 1;
            String text = course.getName() + " · " + course.getClassroom() + " · "
                    + WeekPatternUtils.getDayName(course.getDayOfWeek()) + " 第" + first
                    + (first == last ? "" : "–" + last) + "节";
            if (invalidSpan) text += "\n超出当天节数，整段停用";
            if (!outside.isEmpty()) text += "\n超出学期的周次 " + outside
                    + (outside.size() == course.getWeekPattern().size() ? "（全部停用）" : "（部分停用）")
                    + " · 点此修正";
            if (other != null) text += "\n时间冲突 " + conflicts + " 周，涉及「" + other.getName() + "」等";
            return text;
        }
    }

    public final List<Issue> issues = new ArrayList<>();
    public int requiredWeeks;
    public boolean hasOutsidePeriods;

    public static ArchiveReview check(List<Course> courses, int weeks, int periods) {
        ArchiveReview review = new ArchiveReview();
        review.requiredWeeks = weeks;
        // Bounded by 52 weeks × 7 days × 30 periods, independent of the number of pairs.
        Issue[] occupied = new Issue[weeks * 7 * periods];
        List<Issue> rows = new ArrayList<>();
        for (Course course : courses) {
            Issue row = new Issue(course, weeks, periods);
            rows.add(row);
            for (int w : row.outside) review.requiredWeeks = Math.max(review.requiredWeeks, w);
            if (row.invalidSpan) {
                review.hasOutsidePeriods = true;
                continue;
            }
            for (int w : course.getWeekPattern()) {
                if (w > weeks) continue;
                int slot = ((w - 1) * 7 + course.getDayOfWeek() - 1) * periods + course.getStartPeriod() - 1;
                for (int i = slot; i < slot + course.getDuration(); i++) {
                    Issue prior = occupied[i];
                    if (prior == null) occupied[i] = row;
                    else if (row != prior && ScheduleRules.overlaps(course, prior.course)) {
                        row.other = prior.course;
                        prior.other = course;
                        prior.conflicts.add(w);
                        row.conflicts.add(w);
                    }
                }
            }
        }
        for (Issue row : rows) {
            if (row.invalidSpan || !row.outside.isEmpty() || row.other != null) review.issues.add(row);
        }
        return review;
    }
}

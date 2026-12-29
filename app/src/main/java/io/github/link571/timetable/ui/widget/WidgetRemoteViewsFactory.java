package io.github.link571.timetable.ui.widget;

import io.github.link571.timetable.util.SpecialDays;

import io.github.link571.timetable.ui.widget.TimetableWidgetProvider.Period;
import io.github.link571.timetable.util.PreferenceUtils;
import io.github.link571.timetable.util.DateUtils;
import io.github.link571.timetable.util.ScheduleRules;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import io.github.link571.timetable.R;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.repository.TimetableRepository;
import io.github.link571.timetable.util.WeekPatternUtils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class WidgetRemoteViewsFactory implements RemoteViewsService.RemoteViewsFactory {

    private final Context context;
    private final Period period;
    private String[] times;
    private final int[] dayKeys = new int[8];
    private final List<Course> courses = new ArrayList<>();

    public WidgetRemoteViewsFactory(Context context, Intent intent) {
        this.context = context;
        String value = intent.getStringExtra("period");
        period = value == null ? Period.TODAY : Period.valueOf(value);
    }

    @Override
    public void onCreate() {}

    @Override
    public void onDataSetChanged() {
        courses.clear();
        TimetableRepository repository = TimetableRepository.getInstance(context);
        Semester semester = repository.getActiveSemesterSync();
        if (semester == null) return;
        Calendar cal = period.date();
        int day = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1;
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        int week = DateUtils.weekAt(semester.getStartDate(), cal.getTimeInMillis());
        if (week < 1 || week > semester.getTotalWeeks()) return;
        for (int d = 1; d <= 7; d++) {
            dayKeys[d] = SpecialDays.key(DateUtils.getDateForDay(semester.getStartDate(), week, d));
        }
        times = PreferenceUtils.timesFor(context, semester);
        List<Course> all = repository.getCoursesBySemesterSync(semester.getId());
        for (Course c : SpecialDays.load(context, semester).week(all, week)) {
            if (period != Period.WEEK && c.getDayOfWeek() != day) continue;
            if (ScheduleRules.occurs(c, week, times.length)) courses.add(c);
        }
        courses.sort(java.util.Comparator.comparingInt(Course::getDayOfWeek)
                .thenComparingInt(Course::getStartPeriod));
    }

    @Override
    public RemoteViews getViewAt(int position) {
        if (position < 0 || position >= courses.size()) return null;
        Course course = courses.get(position);
        Context colors = TimetableWidgetProvider.themed(context);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_timetable_item);
        views.setTextViewText(R.id.tv_course_name, course.getName());
        TimetableWidgetProvider.textColor(views, colors, R.id.tv_course_name, R.color.text_primary);
        TimetableWidgetProvider.textColor(views, colors, R.id.tv_time_room, R.color.text_secondary);
        int start = course.getStartPeriod() - 1;
        String day = period == Period.WEEK ? WeekPatternUtils.getDayName(course.getDayOfWeek()) + "  " : "";
        String end = times[start + course.getDuration() - 1];
        String timeInfo = day + times[start].split("-")[0] + "–"
                + end.substring(end.lastIndexOf('-') + 1) + " · " + course.getClassroom();
        views.setTextViewText(R.id.tv_time_room, timeInfo);
        views.setInt(R.id.color_dot, "setColorFilter", course.getColor());

        Intent fillIntent = new Intent();
        views.setOnClickFillInIntent(R.id.widget_row, fillIntent);

        return views;
    }

    @Override
    public int getCount() { return courses.size(); }

    @Override
    public long getItemId(int position) {
        if (position < 0 || position >= courses.size()) return -1;
        Course c = courses.get(position);
        return ScheduleRules.occurrenceId(dayKeys[c.getDayOfWeek()], c.getId());
    }

    @Override
    public boolean hasStableIds() { return true; }

    @Override
    public RemoteViews getLoadingView() { return null; }

    @Override
    public int getViewTypeCount() { return 1; }

    @Override
    public void onDestroy() {}
}

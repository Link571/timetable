package io.github.link571.timetable.ui.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.widget.RemoteViews;

import io.github.link571.timetable.MainActivity;
import io.github.link571.timetable.R;
import io.github.link571.timetable.util.PreferenceUtils;
import io.github.link571.timetable.util.WeekPatternUtils;

import java.util.Calendar;

public class TimetableWidgetProvider extends AppWidgetProvider {
    public static final class Tomorrow extends TimetableWidgetProvider {}
    public static final class Week extends TimetableWidgetProvider {}

    public enum Period {
        TODAY(TimetableWidgetProvider.class, R.string.widget_today_title, R.string.widget_today_empty),
        TOMORROW(Tomorrow.class, R.string.widget_tomorrow, R.string.widget_tomorrow_empty),
        WEEK(Week.class, R.string.widget_week, R.string.widget_week_empty);

        final Class<? extends TimetableWidgetProvider> provider;
        public final int title;
        final int empty;

        Period(Class<? extends TimetableWidgetProvider> provider, int title, int empty) {
            this.provider = provider;
            this.title = title;
            this.empty = empty;
        }

        public int count(Context context) {
            return AppWidgetManager.getInstance(context)
                    .getAppWidgetIds(new ComponentName(context, provider)).length;
        }

        public boolean pin(Context context) {
            if (Build.VERSION.SDK_INT < 26) return false;
            return AppWidgetManager.getInstance(context)
                    .requestPinAppWidget(new ComponentName(context, provider), null, null);
        }

        Calendar date() {
            Calendar date = Calendar.getInstance();
            if (this == TOMORROW) date.add(Calendar.DATE, 1);
            return date;
        }

        String heading() {
            Calendar day = date();
            int weekday = (day.get(Calendar.DAY_OF_WEEK) + 5) % 7;
            if (this != WEEK) return shortDate(day) + " " + WeekPatternUtils.getDayName(weekday + 1);
            day.add(Calendar.DATE, -weekday);
            String monday = shortDate(day);
            day.add(Calendar.DATE, 6);
            return monday + " – " + shortDate(day);
        }

        private String shortDate(Calendar day) {
            return (day.get(Calendar.MONTH) + 1) + "月" + day.get(Calendar.DAY_OF_MONTH) + "日";
        }
    }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (Period period : Period.values()) {
            if (period.provider == getClass()) update(context, manager, ids, period);
        }
    }

    public static void refreshAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (Period period : Period.values()) {
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, period.provider));
            update(context, manager, ids, period);
        }
    }

    // The launcher inflates RemoteViews in its own theme, outside AppCompat's night mode.
    static Context themed(Context context) {
        int mode = PreferenceUtils.appearance(context, PreferenceUtils.MODE);
        if (mode == 0) return context.getApplicationContext();
        Configuration config = new Configuration();
        config.uiMode = mode == 1 ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
        return context.createConfigurationContext(config);
    }

    static void textColor(RemoteViews views, Context colors, int id, int color) {
        if (Build.VERSION.SDK_INT >= 31 && PreferenceUtils.appearance(colors, PreferenceUtils.MODE) == 0) {
            // Resolve in the launcher when it switches between day and night.
            views.setColor(id, "setTextColor", color);
        } else {
            views.setTextColor(id, colors.getColor(color));
        }
    }

    private static void update(Context context, AppWidgetManager manager, int[] ids, Period period) {
        if (ids.length == 0) return;
        Context colors = themed(context);
        boolean dark = (colors.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        boolean automatic = PreferenceUtils.appearance(context, PreferenceUtils.MODE) == 0;
        Intent launch = new Intent(context, MainActivity.class);
        PendingIntent open = PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE);
        int flags = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
        PendingIntent rowClick = PendingIntent.getActivity(context, 1, launch, flags);
        for (int id : ids) {
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_timetable);
            views.setInt(R.id.widget_root, "setBackgroundResource", automatic && Build.VERSION.SDK_INT >= 31
                    ? R.drawable.course_surface : dark ? R.drawable.widget_dark : R.drawable.widget_light);
            views.setTextViewText(R.id.widget_title, context.getString(period.title));
            views.setTextViewText(R.id.tv_date, period.heading());
            views.setTextViewText(R.id.tv_empty, context.getString(period.empty));
            textColor(views, colors, R.id.widget_title, R.color.text_primary);
            textColor(views, colors, R.id.tv_date, R.color.text_secondary);
            textColor(views, colors, R.id.tv_empty, R.color.text_secondary);
            views.setInt(R.id.widget_divider, "setBackgroundColor", colors.getColor(R.color.outline_light));

            Intent intent = new Intent(context, WidgetRemoteViewsService.class)
                    .putExtra("period", period.name())
                    .setData(Uri.parse("timetable://widget/" + id + "/" + period.name() + "/" + dark + "/" + automatic));
            views.setRemoteAdapter(R.id.lv_courses, intent);
            views.setEmptyView(R.id.lv_courses, R.id.tv_empty);
            views.setOnClickPendingIntent(R.id.widget_header, open);
            views.setOnClickPendingIntent(R.id.tv_empty, open);
            views.setPendingIntentTemplate(R.id.lv_courses, rowClick);
            manager.updateAppWidget(id, views);
            manager.notifyAppWidgetViewDataChanged(id, R.id.lv_courses);
        }
    }
}

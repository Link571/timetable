package io.github.link571.timetable.util;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.core.content.ContextCompat;
import androidx.core.app.NotificationCompat;

import io.github.link571.timetable.R;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.receiver.CourseReminderReceiver;

import java.util.List;

public class NotificationHelper {

    public static final String CHANNEL_ID = "course_reminder";
    private static final String TAG = "NotificationHelper";
    private static final String CHANNEL_NAME = "上课提醒";
    /** 一天的毫秒数，用于精确偏移计算，避免 Calendar.WEEK_OF_YEAR 跨年边界问题 */

    public static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("上课前提醒通知");
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    // One pending alarm for the earliest occurrence, regardless of semester size.
    public static void scheduleNext(Context context, Semester semester, List<Course> courses,
                                    long firedAt) {
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        if (manager == null) return;
        Intent intent = new Intent(context, CourseReminderReceiver.class).setAction("timetable.NEXT");
        PendingIntent old = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (old != null) manager.cancel(old);
        if (semester == null || !PreferenceUtils.isReminderEnabled(context)) return;

        long now = System.currentTimeMillis();
        long next = Long.MAX_VALUE;
        long advance = PreferenceUtils.getReminderMinutes(context) * 60000L;
        String[] times = PreferenceUtils.getPeriodTimes(context);
        SpecialDays days = SpecialDays.load(context, semester);
        for (int week = 1; week <= semester.getTotalWeeks(); week++) {
            for (Course course : days.week(courses, week)) {
                if (!course.getWeekPattern().contains(week)) continue;
                int period = course.getStartPeriod();
                if (!ScheduleRules.validSpan(period, course.getDuration(), times.length)) continue;
                int minutes = ScheduleRules.minutes(times[period - 1].split("-")[0]);
                if (minutes < 0) continue;
                java.util.Calendar start = DateUtils.getDateForDay(semester.getStartDate(), week, course.getDayOfWeek());
                start.set(java.util.Calendar.HOUR_OF_DAY, minutes / 60);
                start.set(java.util.Calendar.MINUTE, minutes % 60);
                long trigger = start.getTimeInMillis() - advance;
                if (trigger == firedAt && now < start.getTimeInMillis()) {
                    showReminderNotification(context, course.getName(), course.getClassroom(), period);
                } else if (trigger > now) {
                    next = Math.min(next, trigger);
                }
            }
        }
        if (next == Long.MAX_VALUE) return;
        intent.putExtra("trigger", next);
        PendingIntent alarm = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            if (canScheduleExactAlarms(manager)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm);
                return;
            }
        } catch (SecurityException denied) {
            Log.w(TAG, "Exact alarms unavailable", denied);
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm);
    }

    public static void showReminderNotification(Context context, String courseName,
                                                 String classroom, int periodNumber) {
        if (!canPostNotifications(context)) return;

        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;

        String timeInfo = WeekPatternUtils.getPeriodTime(context, periodNumber);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentIntent(PendingIntent.getActivity(context, 1,
                    new Intent(context, io.github.link571.timetable.MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
            .setSmallIcon(R.drawable.ic_timetable)
            .setContentTitle("上课提醒：" + courseName)
            .setContentText("地点：" + classroom + " | 第" + periodNumber + "节 " + timeInfo)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true);

        manager.notify(courseName.hashCode(), builder.build());
    }

    public static boolean canPostNotifications(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
            || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean canScheduleExactAlarms(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        return alarmManager != null && canScheduleExactAlarms(alarmManager);
    }

    private static boolean canScheduleExactAlarms(AlarmManager alarmManager) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms();
    }
}

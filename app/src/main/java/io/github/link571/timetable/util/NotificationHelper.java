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
    public static long scheduleNext(Context context, Semester semester, List<Course> courses,
                                    long firedAt) {
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        if (manager == null) return 0;
        android.content.SharedPreferences receipts = context.getSharedPreferences("reminder_receipts", Context.MODE_PRIVATE);
        long planned = receipts.getLong("planned", firedAt);
        // A broadcast already queued before a schedule change must not consume the new alarm.
        if (firedAt > 0 && firedAt != planned) return planned;
        Intent intent = new Intent(context, CourseReminderReceiver.class).setAction("timetable.NEXT");
        PendingIntent old = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (old != null) manager.cancel(old);
        long now = System.currentTimeMillis();
        SpecialDays days = semester == null ? null : SpecialDays.load(context, semester);
        String[] times = semester == null ? new String[0] : PreferenceUtils.timesFor(context, semester);
        java.util.Set<String> previous = receipts.getStringSet("sent", java.util.Collections.emptySet());
        java.util.Set<String> sent = new java.util.HashSet<>();
        java.util.Map<Long,String> valid = semester == null ? java.util.Collections.emptyMap()
                : ReminderPlan.receipts(semester, courses, days, times, now);
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        for (String receipt : previous) {
            int split = receipt.indexOf(':');
            long key = Long.parseLong(split < 0 ? receipt : receipt.substring(0, split));
            String current = valid.get(key);
            // Adopt v2.4.1 receipts once without repeating an already delivered reminder.
            if (current != null && (split < 0 || current.equals(receipt))) sent.add(current);
            else if (notifications != null) notifications.cancel("lesson:" + key, 1);
        }
        long next = semester == null || !PreferenceUtils.isReminderEnabled(context) ? 0 :
                ReminderPlan.next(semester, courses, days, times, PreferenceUtils.getReminderMinutes(context),
                now, firedAt, key -> sent.contains(valid.get(key)), (course, key) -> {
                    String receipt = valid.get(key);
                    if (receipt != null && showReminderNotification(context, course, key)) sent.add(receipt);
                });
        if ((!sent.equals(previous) || next != receipts.getLong("planned", -1))
                && !receipts.edit().putStringSet("sent", sent).putLong("planned",next).commit())
            Log.w(TAG, "Could not persist notification receipts");
        if (next == 0) return 0;
        intent.putExtra("trigger", next);
        PendingIntent alarm = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            if (canScheduleExactAlarms(manager)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm);
                return next;
            }
        } catch (SecurityException denied) {
            Log.w(TAG, "Exact alarms unavailable", denied);
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm);
        return next;
    }

    private static boolean showReminderNotification(Context context, Course course, long key) {
        int period = course.getStartPeriod();
        return post(context, "lesson:" + key, "上课提醒：" + course.getName(),
                "地点：" + course.getClassroom() + " | 第" + period + "节 "
                        + WeekPatternUtils.getPeriodTime(context, period));
    }

    public static boolean channelEnabled(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = manager == null ? null : manager.getNotificationChannel(CHANNEL_ID);
        return channel != null && channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    public static boolean test(Context context) {
        return post(context, "test", "课程表 · 测试通知", "通知发送正常。测试不会改变下一次上课提醒。");
    }

    private static boolean post(Context context, String tag, String title, String text) {
        if (!canPostNotifications(context) || !channelEnabled(context)) return false;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return false;
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentIntent(PendingIntent.getActivity(context, 1,
                    new Intent(context, io.github.link571.timetable.MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
            .setSmallIcon(R.drawable.ic_timetable)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true);

        try {
            manager.notify(tag, 1, builder.build());
            return true;
        } catch (SecurityException denied) {
            return false;
        }
    }

    public static boolean canPostNotifications(Context context) {
        return androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
            && (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
            || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED);
    }

    public static boolean canScheduleExactAlarms(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        return alarmManager != null && canScheduleExactAlarms(alarmManager);
    }

    private static boolean canScheduleExactAlarms(AlarmManager alarmManager) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms();
    }
}

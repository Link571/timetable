package io.github.link571.timetable.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import io.github.link571.timetable.data.AppExecutors;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.repository.TimetableRepository;
import io.github.link571.timetable.util.NotificationHelper;
import io.github.link571.timetable.util.PreferenceUtils;

import java.util.List;

public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        boolean exactGranted = android.os.Build.VERSION.SDK_INT >= 31
                && android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action)
                && NotificationHelper.canScheduleExactAlarms(context);
        if (!exactGranted && !Intent.ACTION_BOOT_COMPLETED.equals(action) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                && !Intent.ACTION_TIME_CHANGED.equals(action) && !Intent.ACTION_TIMEZONE_CHANGED.equals(action)) return;
        PendingResult result = goAsync();
        AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                TimetableRepository.getInstance(context).handleAlarm(0L);
                io.github.link571.timetable.ui.widget.TimetableWidgetProvider.refreshAll(context);
            } finally {
                result.finish();
            }
        });
    }
}

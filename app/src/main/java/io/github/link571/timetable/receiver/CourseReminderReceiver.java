package io.github.link571.timetable.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import io.github.link571.timetable.util.NotificationHelper;

public class CourseReminderReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!"timetable.NEXT".equals(intent.getAction())) return;
        long trigger = intent.getLongExtra("trigger", 0L);
        PendingResult result = goAsync();
        io.github.link571.timetable.data.AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                io.github.link571.timetable.repository.TimetableRepository.getInstance(context).handleAlarm(trigger);
            } finally {
                result.finish();
            }
        });
    }
}

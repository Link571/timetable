package com.example.timetable.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.example.timetable.util.NotificationHelper;

public class CourseReminderReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!"timetable.NEXT".equals(intent.getAction())) return;
        long trigger = intent.getLongExtra("trigger", 0L);
        PendingResult result = goAsync();
        com.example.timetable.data.AppExecutors.getInstance().diskIO().execute(() -> {
            try {
                com.example.timetable.repository.TimetableRepository.getInstance(context).handleAlarm(trigger);
            } finally {
                result.finish();
            }
        });
    }
}

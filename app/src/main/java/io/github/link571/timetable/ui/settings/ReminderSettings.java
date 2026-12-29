package io.github.link571.timetable.ui.settings;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

import io.github.link571.timetable.databinding.SettingsScreenBinding;
import io.github.link571.timetable.R;
import io.github.link571.timetable.util.NotificationHelper;
import io.github.link571.timetable.util.PreferenceUtils;


final class ReminderSettings {
    private final Fragment host;
    private SettingsScreenBinding binding;
    private SettingsViewModel viewModel;
    private final androidx.activity.result.ActivityResultLauncher<String> notificationPermission;

    ReminderSettings(Fragment host) {
        this.host = host;
        notificationPermission =
            host.registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(), granted -> {
                if (binding == null) return;
                if (granted) {
                    requestExactAlarmPermissionIfNeeded();
                    viewModel.rescheduleReminders();
                } else {
                    binding.switchReminder.setChecked(false);
                    Toast.makeText(host.requireContext(), "未授予通知权限，提醒已关闭", Toast.LENGTH_SHORT).show();
                }
            });

    }

    void unbind() { binding = null; }

    void bind(SettingsScreenBinding binding, SettingsViewModel viewModel) {
        this.binding = binding;
        this.viewModel = viewModel;
        setupReminderSettings();
    }

    void updateReminderStatus() {
        if (binding == null || binding.panelReminder.getVisibility() != View.VISIBLE) return;
        android.content.Context context = host.requireContext();
        boolean enabled = PreferenceUtils.isReminderEnabled(context);
        boolean allowed = NotificationHelper.canPostNotifications(context);
        boolean channel = NotificationHelper.channelEnabled(context);
        boolean exact = NotificationHelper.canScheduleExactAlarms(context);
        Long trigger = viewModel.nextReminder().getValue();
        String next;
        if (!enabled) next = "未开启提醒";
        else if (!allowed || !channel) next = "通知被阻止，请检查系统设置";
        else if (trigger == null) next = "计算中…";
        else if (trigger <= System.currentTimeMillis()) next = "暂无待提醒课程";
        else next = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                .format(new java.util.Date(trigger));
        binding.reminderStatus.setText(host.getString(R.string.reminder_diagnostics,
                allowed ? "已允许" : "已关闭",
                Build.VERSION.SDK_INT < 26 ? "跟随系统通知" : channel ? "已开启" : "已关闭",
                exact ? "可用" : "未授权，提醒可能延迟", next, java.util.TimeZone.getDefault().getID()));
        binding.alarmSettings.setVisibility(exact ? View.GONE : View.VISIBLE);
    }

    private void openNotificationSettings() {
        String pkg = host.requireContext().getPackageName();
        Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
        Intent intent = details;
        if (Build.VERSION.SDK_INT >= 26) {
            if (NotificationHelper.canPostNotifications(host.requireContext())) {
                intent = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CHANNEL_ID);
            } else intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, pkg);
        }
        try {
            host.startActivity(intent);
        } catch (android.content.ActivityNotFoundException e) {
            host.startActivity(details);
        }
    }

    private void setupReminderSettings() {
        viewModel.nextReminder().observe(host.getViewLifecycleOwner(), ignored -> updateReminderStatus());
        binding.notificationSettings.setOnClickListener(v -> openNotificationSettings());
        binding.alarmSettings.setOnClickListener(v -> requestExactAlarmPermissionIfNeeded());
        binding.testNotification.setOnClickListener(v -> {
            boolean sent = NotificationHelper.test(host.requireContext());
            Toast.makeText(host.requireContext(), sent ? "已发送测试通知" : "请先在系统通知设置中开启通知和上课提醒渠道",
                    Toast.LENGTH_LONG).show();
            updateReminderStatus();
        });
        binding.switchReminder.setChecked(PreferenceUtils.isReminderEnabled(host.requireContext()));
        binding.switchReminder.setOnCheckedChangeListener((buttonView, isChecked) -> {
            PreferenceUtils.setReminderEnabled(host.requireContext(), isChecked);
            updateReminderStatus();
            if (isChecked) {
                if (Build.VERSION.SDK_INT >= 33 && !NotificationHelper.canPostNotifications(host.requireContext())) {
                    notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS);
                    return;
                }
                requestExactAlarmPermissionIfNeeded();
                viewModel.rescheduleReminders();
            } else {
                viewModel.cancelReminders();
            }
        });

        updateMinutesDisplay();
        binding.btnMinutesMinus.setOnClickListener(v -> {
            int current = PreferenceUtils.getReminderMinutes(host.requireContext());
            if (current > 5) {
                PreferenceUtils.setReminderMinutes(host.requireContext(), current - 5);
                updateMinutesDisplay();
                if (PreferenceUtils.isReminderEnabled(host.requireContext())) {
                    viewModel.rescheduleReminders();
                }
            }
        });
        binding.btnMinutesPlus.setOnClickListener(v -> {
            int current = PreferenceUtils.getReminderMinutes(host.requireContext());
            if (current < 60) {
                PreferenceUtils.setReminderMinutes(host.requireContext(), current + 5);
                updateMinutesDisplay();
                if (PreferenceUtils.isReminderEnabled(host.requireContext())) {
                    viewModel.rescheduleReminders();
                }
            }
        });
    }

    void updateMinutesDisplay() {
        int minutes = PreferenceUtils.getReminderMinutes(host.requireContext());
        binding.tvMinutesDisplay.setText(host.getString(R.string.minutes_display, minutes));
    }

    private void requestExactAlarmPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S
            || NotificationHelper.canScheduleExactAlarms(host.requireContext())) {
            return;
        }

        Toast.makeText(host.requireContext(), R.string.exact_alarm_permission_hint, Toast.LENGTH_LONG).show();
        Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
        intent.setData(Uri.parse("package:" + host.requireContext().getPackageName()));
        try {
            host.startActivity(intent);
        } catch (android.content.ActivityNotFoundException unavailable) {
            Toast.makeText(host.requireContext(), "请在系统设置中允许闹钟和提醒", Toast.LENGTH_LONG).show();
        }
    }
}

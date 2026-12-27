package io.github.link571.timetable.ui.settings;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.RadioGroup;
import io.github.link571.timetable.MainActivity;
import io.github.link571.timetable.ui.widget.TimetableWidgetProvider;
import io.github.link571.timetable.ui.widget.TimetableWidgetProvider.Period;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import io.github.link571.timetable.BuildConfig;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.databinding.SettingsScreenBinding;
import io.github.link571.timetable.R;
import io.github.link571.timetable.util.ColorUtils;
import io.github.link571.timetable.util.DateUtils;
import io.github.link571.timetable.util.NotificationHelper;
import io.github.link571.timetable.util.PreferenceUtils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import io.github.link571.timetable.databinding.ItemSemesterBinding;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SettingsFragment extends Fragment {

    private final androidx.activity.result.ActivityResultLauncher<String> backgroundPicker =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(),
                    uri -> {
                        if (uri != null) GridStyle.saveImage(requireContext(), uri);
                    });

    private SettingsScreenBinding binding;
    private Runnable widgetFallback;
    private int selectedMenu;
    private int menuScroll;

    /** In a two-pane layout the settings root shows the default semester pane. */
    public boolean closeDetail() {
        if (binding == null || selectedMenu == 0) return false;
        showPage(0);
        return true;
    }

    private void setupMenu(Bundle state) {
        selectedMenu = state == null ? 0 : state.getInt("settings_page");
        menuScroll = state == null ? 0 : state.getInt("settings_scroll");
        binding.settingsBack.setOnClickListener(v -> closeDetail());
        for (View entry : new View[]{binding.menuSemester, binding.menuWeek, binding.menuReminder,
                binding.menuDisplay, binding.menuTheme, binding.menuFont, binding.menuWidgets,
                binding.menuTransfer, binding.menuAbout}) {
            entry.setOnClickListener(v -> {
                menuScroll = binding.menuScroll.getScrollY();
                showPage(v.getId());
            });
        }
        showPage(selectedMenu);
    }

    private void showPage(int menuId) {
        cancelWidgetFallback();
        boolean split = getResources().getBoolean(R.bool.settings_two_pane);
        if (selectedMenu != 0) {
            View previous = binding.settingsMenu.findViewById(selectedMenu);
            if (previous != null) previous.setActivated(false);
        }
        if (menuId != 0 && binding.settingsMenu.findViewById(menuId) == null) menuId = 0;
        selectedMenu = menuId;
        if (split && menuId == 0) menuId = R.id.menu_semester;
        boolean detail = menuId != 0;
        binding.menuScroll.setVisibility(split || !detail ? View.VISIBLE : View.GONE);
        binding.detailScroll.setVisibility(detail ? View.VISIBLE : View.GONE);
        binding.settingsBack.setVisibility(split ? View.GONE : View.VISIBLE);
        binding.detailHeader.setVisibility(View.VISIBLE);
        binding.menuSemester.setActivated(split && menuId == R.id.menu_semester);
        binding.btnAddSemester.setVisibility(menuId == R.id.menu_semester ? View.VISIBLE : View.GONE);
        binding.panelSemester.setVisibility(menuId == R.id.menu_semester ? View.VISIBLE : View.GONE);
        binding.panelWeek.setVisibility(menuId == R.id.menu_week ? View.VISIBLE : View.GONE);
        binding.panelReminder.setVisibility(menuId == R.id.menu_reminder ? View.VISIBLE : View.GONE);
        updateReminderStatus();
        binding.panelDisplay.setVisibility(menuId == R.id.menu_display ? View.VISIBLE : View.GONE);
        binding.panelTheme.setVisibility(menuId == R.id.menu_theme ? View.VISIBLE : View.GONE);
        binding.panelFonts.getRoot().setVisibility(menuId == R.id.menu_font ? View.VISIBLE : View.GONE);
        binding.panelWidgets.getRoot().setVisibility(menuId == R.id.menu_widgets ? View.VISIBLE : View.GONE);
        binding.panelTransfer.getRoot().setVisibility(menuId == R.id.menu_transfer ? View.VISIBLE : View.GONE);
        binding.panelAbout.setVisibility(menuId == R.id.menu_about ? View.VISIBLE : View.GONE);
        if (detail) {
            TextView entry = binding.settingsMenu.findViewById(menuId);
            entry.setActivated(split);
            binding.detailTitle.setText(entry.getText());
        }
        ViewCompat.setAccessibilityPaneTitle(binding.detailScroll, binding.detailTitle.getText());
        binding.detailScroll.scrollTo(0, 0);
        if (!detail) {
            View list = binding.menuScroll;
            list.post(() -> list.scrollTo(0, menuScroll));
        }
    }

    @Override public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (hidden) closeDetail();
    }

    @Override public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        if (!isHidden()) {
            state.putInt("settings_page", selectedMenu);
        }
        if (binding != null && selectedMenu == R.id.menu_font) {
            state.putInt("font_choice", fontChoice());
            state.putInt("font_size", (int) binding.panelFonts.sizeSlider.getValue());
        }
        state.putInt("settings_scroll", selectedMenu == 0 && binding != null
                ? binding.menuScroll.getScrollY() : menuScroll);
    }

    private final androidx.activity.result.ActivityResultLauncher<String> exportFile =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
                    uri -> { if (uri != null) transfer(1, uri); });
    private final androidx.activity.result.ActivityResultLauncher<String[]> importFile =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                    uri -> { if (uri != null) transfer(2, uri); });

    private void transfer(int mode, Uri uri) {
        if (mode == 2) {
            ArchiveDialog.open(uri).show(getChildFragmentManager(), "archive_preview");
            return;
        }
        android.content.Context context = requireContext().getApplicationContext();
        io.github.link571.timetable.data.AppExecutors.getInstance().diskIO().execute(() -> {
            io.github.link571.timetable.repository.SemesterArchive archive = new io.github.link571.timetable.repository.SemesterArchive(context);
            String message;
            try {
                if (mode == 0) archive.copy();
                else archive.exportTo(uri);
                message = mode == 1 ? "课表已导出" : "已创建并切换至新学期，请核对开学日期";
            } catch (Exception error) {
                message = error instanceof IllegalStateException ? "请先创建学期" : "操作失败，请检查文件格式或读写权限";
            }
            String result = message;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                    Toast.makeText(context, result, Toast.LENGTH_LONG).show());
        });
    }
    private SettingsViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = SettingsScreenBinding.inflate(inflater, container, false);
        // 适配状态栏：给根布局添加顶部内边距
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int statusBarHeight = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            v.setPadding(v.getPaddingLeft(), statusBarHeight, v.getPaddingRight(), v.getPaddingBottom());
            float density = getResources().getDisplayMetrics().density;
            int clearance = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom + Math.round(84 * density);
            View body = binding.settingsBody;
            body.setPadding(body.getPaddingLeft(), body.getPaddingTop(), body.getPaddingRight(), clearance);
            View menu = binding.settingsMenu;
            menu.setPadding(menu.getPaddingLeft(), menu.getPaddingTop(), menu.getPaddingRight(), clearance);
            return insets;
        });
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(SettingsViewModel.class);

        setupMenu(savedInstanceState);
        binding.panelTransfer.transferActions.setClipToOutline(true);
        binding.panelTransfer.scanImport.setOnClickListener(v -> io.github.link571.timetable.recognition.ScanActivity.open(requireContext()));
        binding.panelTransfer.actionCopy.setOnClickListener(v -> transfer(0, null));
        binding.panelTransfer.actionExport.setOnClickListener(v -> exportFile.launch("timetable.json"));
        binding.panelTransfer.actionImport.setOnClickListener(v ->
                importFile.launch(new String[]{"application/json", "text/plain"}));
        setupReminderSettings();
        setupThemeColorPicker();
        setupWeekModeToggle();
        setupFonts(savedInstanceState);
        bindWidget(binding.panelWidgets.pinToday, binding.panelWidgets.addToday, Period.TODAY);
        bindWidget(binding.panelWidgets.pinTomorrow, binding.panelWidgets.addTomorrow, Period.TOMORROW);
        bindWidget(binding.panelWidgets.pinWeek, binding.panelWidgets.addWeek, Period.WEEK);
        binding.panelWidgets.widgetHelp.setOnClickListener(v -> showWidgetHelp());

        // 动态设置版本号
        binding.tvAppVersion.setText(getString(R.string.app_version, BuildConfig.VERSION_NAME));
        binding.githubAddress.setText(GitHubRelease.REPOSITORY.substring("https://".length()));
        binding.githubRepo.setOnClickListener(v -> openLink(GitHubRelease.REPOSITORY));
        binding.openLicense.setOnClickListener(v -> showLicense());
        binding.checkUpdates.setOnClickListener(v -> viewModel.checkUpdates());
        viewModel.getUpdate().observe(getViewLifecycleOwner(), this::showUpdate);

        var activeTerm = viewModel.getActiveSemester();
        binding.menuSpecial.setOnClickListener(v -> {
            Semester term = activeTerm.getValue();
            if (term == null) Toast.makeText(requireContext(),"请先创建学期",Toast.LENGTH_SHORT).show();
            else new SpecialDayDialog(requireContext(), term).show();
        });
        binding.menuAppearance.setOnClickListener(v -> GridStyle.show(requireContext(), () -> backgroundPicker.launch("image/*")));
        binding.menuTime.setOnClickListener(v -> {
            new CourseTimeSettingsDialog().show(getParentFragmentManager(), "CourseTimeSettings");
        });

        viewModel.getAllSemesters().observe(getViewLifecycleOwner(), this::renderSemesters);
        binding.btnAddSemester.setOnClickListener(v -> AddSemesterDialog.show(this));

        activeTerm.observe(getViewLifecycleOwner(), semester -> {
            var panel = binding.panelTransfer;
            panel.term.setText(semester == null ? getString(R.string.transfer_empty) : semester.getName());
            panel.termInfo.setVisibility(semester == null ? View.GONE : View.VISIBLE);
            if (semester != null) {
                panel.termInfo.setText(getString(R.string.semester_info,
                        DateUtils.formatMondayDate(semester.getStartDate()), semester.getTotalWeeks()));
            }
            for (View action : new View[]{panel.actionCopy, panel.actionExport}) {
                action.setEnabled(semester != null);
                action.setAlpha(semester == null ? .45f : 1f);
            }
            binding.btnWeekMinus.setEnabled(semester != null);
            binding.btnWeekPlus.setEnabled(semester != null);
            if (semester != null) {
                setupWeekStepper(semester);
            } else {
                binding.tvAutoWeek.setText(R.string.settings_no_term);
                binding.tvWeekDisplay.setText("—");
            }
        });

    }

    private void renderSemesters(List<Semester> semesters) {
        binding.semesterEmpty.setVisibility(semesters.isEmpty() ? View.VISIBLE : View.GONE);
        binding.semesterList.removeAllViews();
        SimpleDateFormat dates = new SimpleDateFormat("yyyy年M月d日", Locale.CHINA);
        for (Semester semester : semesters) {
            ItemSemesterBinding item = ItemSemesterBinding.inflate(getLayoutInflater(), binding.semesterList, false);
            String name = semester.getName();
            boolean current = semester.isActive();
            item.semesterName.setText(name);
            item.semesterDate.setText(dates.format(new Date(semester.getStartDate())));
            item.currentBadge.setVisibility(current ? View.VISIBLE : View.GONE);
            item.getRoot().setStrokeWidth(current ? Math.round(getResources().getDisplayMetrics().density * 1.5f) : 0);
            item.getRoot().setSelected(current);
            item.getRoot().setOnClickListener(v -> {
                if (!current) viewModel.activateSemester(semester.getId());
            });
            item.btnEditSemester.setContentDescription(getString(R.string.edit_named_semester, name));
            item.btnEditSemester.setOnClickListener(v -> AddSemesterDialog.edit(this, semester));
            item.btnDeleteSemester.setContentDescription(getString(R.string.delete_named_semester, name));
            item.btnDeleteSemester.setOnClickListener(v -> showDeleteSemesterDialog(semester));
            binding.semesterList.addView(item.getRoot());
        }
    }

    private void openLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            Toast.makeText(requireContext(), R.string.no_browser, Toast.LENGTH_SHORT).show();
        }
    }

    private void showLicense() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                requireContext().getAssets().open("LICENSE"), StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                text.append(line).append('\n');
            }
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.open_source_license)
                    .setMessage(text.toString().trim())
                    .setPositiveButton(R.string.license_close, null)
                    .show();
        } catch (IOException e) {
            Toast.makeText(requireContext(), R.string.license_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    private void showUpdate(GitHubRelease release) {
        boolean checking = release.status == GitHubRelease.Status.CHECKING;
        binding.checkUpdates.setEnabled(!checking);
        binding.checkUpdates.setText(checking ? R.string.checking_updates : R.string.check_updates);
        binding.updateStatus.setVisibility(checking ? View.GONE : View.VISIBLE);
        binding.viewRelease.setVisibility(checking || release.status == GitHubRelease.Status.CURRENT
                ? View.GONE : View.VISIBLE);
        binding.viewRelease.setOnClickListener(v -> openLink(release.status == GitHubRelease.Status.NEWER
                ? GitHubRelease.RELEASES + "/tag/" + release.tag : GitHubRelease.RELEASES));
        switch (release.status) {
            case NEWER:
                binding.updateStatus.setText(getString(R.string.update_available, release.tag));
                break;
            case CURRENT: binding.updateStatus.setText(R.string.latest_installed); break;
            case MISSING: binding.updateStatus.setText(R.string.release_missing); break;
            case LIMIT: binding.updateStatus.setText(R.string.release_limit); break;
            case UNKNOWN_TAG: binding.updateStatus.setText(R.string.release_unknown); break;
            case FAILED: binding.updateStatus.setText(R.string.release_failed); break;
            case CHECKING: break;
        }
    }

    private void setupWeekStepper(Semester semester) {
        int autoWeek = DateUtils.calculateCurrentWeek(semester.getStartDate(), semester.getTotalWeeks());
        binding.tvWeekDisplay.setText(getString(R.string.week_display, autoWeek));
        binding.btnWeekMinus.setOnClickListener(v -> calibrate(semester, autoWeek - 1));
        binding.btnWeekPlus.setOnClickListener(v -> calibrate(semester, autoWeek + 1));
        binding.tvAutoWeek.setText(getString(R.string.auto_week_hint, autoWeek));
    }

    private void calibrate(Semester semester, int week) {
        if (week < 1 || week > semester.getTotalWeeks()) return;
        Calendar monday = Calendar.getInstance();
        monday.setTimeInMillis(DateUtils.getNearestMonday(System.currentTimeMillis()));
        monday.add(Calendar.DATE, (1 - week) * 7);
        new MaterialAlertDialogBuilder(requireContext()).setTitle("校准第" + week + "周")
                .setMessage("开学日期将调整为 " + DateUtils.formatMondayDate(monday.getTimeInMillis()) + "，课程提醒同步更新。")
                .setNegativeButton("取消", null).setPositiveButton("确定", (d, w) -> {
                    semester.setCurrentWeek(week);
                    semester.setStartDate(monday.getTimeInMillis());
                    viewModel.updateSemester(semester);
                }).show();
    }

    private final androidx.activity.result.ActivityResultLauncher<String> notificationPermission =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(), granted -> {
                if (binding == null) return;
                if (granted) {
                    requestExactAlarmPermissionIfNeeded();
                    viewModel.rescheduleReminders();
                } else {
                    binding.switchReminder.setChecked(false);
                    Toast.makeText(requireContext(), "未授予通知权限，提醒已关闭", Toast.LENGTH_SHORT).show();
                }
            });

    @Override public void onStart() {
        super.onStart();
        if (PreferenceUtils.isReminderEnabled(requireContext())) viewModel.rescheduleReminders();
    }

    @Override public void onResume() {
        super.onResume();
        updateReminderStatus();
    }

    private void updateReminderStatus() {
        if (binding == null || selectedMenu != R.id.menu_reminder) return;
        android.content.Context context = requireContext();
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
        binding.reminderStatus.setText(getString(R.string.reminder_diagnostics,
                allowed ? "已允许" : "已关闭",
                Build.VERSION.SDK_INT < 26 ? "跟随系统通知" : channel ? "已开启" : "已关闭",
                exact ? "可用" : "未授权，提醒可能延迟", next, java.util.TimeZone.getDefault().getID()));
        binding.alarmSettings.setVisibility(exact ? View.GONE : View.VISIBLE);
    }

    private void openNotificationSettings() {
        String pkg = requireContext().getPackageName();
        Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
        Intent intent = details;
        if (Build.VERSION.SDK_INT >= 26) {
            if (NotificationHelper.canPostNotifications(requireContext())) {
                intent = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CHANNEL_ID);
            } else intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, pkg);
        }
        try {
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException e) {
            startActivity(details);
        }
    }

    private void setupReminderSettings() {
        viewModel.nextReminder().observe(getViewLifecycleOwner(), ignored -> updateReminderStatus());
        binding.notificationSettings.setOnClickListener(v -> openNotificationSettings());
        binding.alarmSettings.setOnClickListener(v -> requestExactAlarmPermissionIfNeeded());
        binding.testNotification.setOnClickListener(v -> {
            boolean sent = NotificationHelper.test(requireContext());
            Toast.makeText(requireContext(), sent ? "已发送测试通知" : "请先在系统通知设置中开启通知和上课提醒渠道",
                    Toast.LENGTH_LONG).show();
            updateReminderStatus();
        });
        binding.switchReminder.setChecked(PreferenceUtils.isReminderEnabled(requireContext()));
        binding.switchReminder.setOnCheckedChangeListener((buttonView, isChecked) -> {
            PreferenceUtils.setReminderEnabled(requireContext(), isChecked);
            updateReminderStatus();
            if (isChecked) {
                if (Build.VERSION.SDK_INT >= 33 && !NotificationHelper.canPostNotifications(requireContext())) {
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
            int current = PreferenceUtils.getReminderMinutes(requireContext());
            if (current > 5) {
                PreferenceUtils.setReminderMinutes(requireContext(), current - 5);
                updateMinutesDisplay();
                if (PreferenceUtils.isReminderEnabled(requireContext())) {
                    viewModel.rescheduleReminders();
                }
            }
        });
        binding.btnMinutesPlus.setOnClickListener(v -> {
            int current = PreferenceUtils.getReminderMinutes(requireContext());
            if (current < 60) {
                PreferenceUtils.setReminderMinutes(requireContext(), current + 5);
                updateMinutesDisplay();
                if (PreferenceUtils.isReminderEnabled(requireContext())) {
                    viewModel.rescheduleReminders();
                }
            }
        });
    }

    private void updateMinutesDisplay() {
        int minutes = PreferenceUtils.getReminderMinutes(requireContext());
        binding.tvMinutesDisplay.setText(getString(R.string.minutes_display, minutes));
    }

    private void requestExactAlarmPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S
            || NotificationHelper.canScheduleExactAlarms(requireContext())) {
            return;
        }

        Toast.makeText(requireContext(), R.string.exact_alarm_permission_hint, Toast.LENGTH_LONG).show();
        Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
        intent.setData(Uri.parse("package:" + requireContext().getPackageName()));
        try {
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException unavailable) {
            Toast.makeText(requireContext(), "请在系统设置中允许闹钟和提醒", Toast.LENGTH_LONG).show();
        }
    }

    private void bindOptions(RadioGroup group, String key) {
        int option = PreferenceUtils.appearance(requireContext(), key);
        group.check(group.getChildAt(option).getId());
        group.setOnCheckedChangeListener((buttons, id) -> {
            int index = buttons.indexOfChild(buttons.findViewById(id));
            if (index < 0 || index == PreferenceUtils.appearance(requireContext(), key)) return;
            PreferenceUtils.setAppearance(requireContext(), key, index);
            if (PreferenceUtils.MODE.equals(key)) TimetableWidgetProvider.refreshAll(requireContext());
            ((MainActivity) requireActivity()).applyAppearance();
        });
    }

    private void setupThemeColorPicker() {
        bindOptions(binding.themeMode, PreferenceUtils.MODE);
        bindOptions(binding.themeBar, PreferenceUtils.BAR);
        bindOptions(binding.themeGlass, PreferenceUtils.GLASS);
        int selected = PreferenceUtils.getThemeColor(requireContext());
        float density = getResources().getDisplayMetrics().density;
        String[] names = getResources().getStringArray(R.array.theme_colors);
        LinearLayout row = null;
        int columns = 6;
        for (int i = 0; i <= ColorUtils.PREDEFINED_COLORS.length; i++) {
            if (i % columns == 0) {
                row = new LinearLayout(requireContext());
                row.setWeightSum(columns);
                binding.themeColorPicker.addView(row, LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
            }
            int color = i == 0 ? 0xFF1565C0 : ColorUtils.PREDEFINED_COLORS[i - 1];
            TextView swatch = new TextView(requireContext());
            swatch.setContentDescription(names[i]);
            swatch.setGravity(android.view.Gravity.CENTER);
            swatch.setTextSize(19);
            swatch.setTextColor(androidx.core.graphics.ColorUtils.calculateLuminance(color) > .4
                    ? android.graphics.Color.BLACK : android.graphics.Color.WHITE);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(color);
            swatch.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                int width = r - l, height = b - t;
                if (width == oldR - oldL && height == oldB - oldT) return;
                int size = Math.min(Math.round(34 * density), Math.min(width, height) - Math.round(6 * density));
                int x = (width - size) / 2, y = (height - size) / 2;
                view.setBackground(new android.graphics.drawable.InsetDrawable(circle, x, y, x, y));
                view.setPadding(0, 0, 0, 0);
            });
            swatch.setFocusable(true);
            swatch.setSelected(color == selected);
            swatch.setText(color == selected ? "✓" : "");
            swatch.setOnClickListener(v -> {
                PreferenceUtils.setThemeColor(requireContext(), color);
                for (int r = 0; r < binding.themeColorPicker.getChildCount(); r++) {
                    LinearLayout line = (LinearLayout) binding.themeColorPicker.getChildAt(r);
                    for (int c = 0; c < line.getChildCount(); c++) {
                        TextView item = (TextView) line.getChildAt(c);
                        item.setSelected(item == v);
                        item.setText(item == v ? "✓" : "");
                    }
                }
                ((MainActivity) requireActivity()).applyAppearance();
            });
            row.addView(swatch, new LinearLayout.LayoutParams(0, Math.round(48 * density), 1));
        }
    }

    private void bindWidget(View row, View button, Period period) {
        View.OnClickListener listener = v -> pinWidget(period);
        row.setOnClickListener(listener);
        button.setOnClickListener(listener);
    }

    private void pinWidget(Period period) {
        cancelWidgetFallback();
        int count = widgetCount(period);
        try {
            if (period.pin(requireContext())) {
                Toast.makeText(requireContext(), getString(R.string.widget_pending,
                        getString(period.title)), Toast.LENGTH_SHORT).show();
                monitorWidgetRequest(period, count);
                return;
            }
        } catch (RuntimeException error) {
            android.util.Log.w("WidgetPin", "Launcher rejected widget request", error);
        }
        showWidgetHelp();
    }

    private int widgetCount(Period period) {
        try {
            return period.count(requireContext());
        } catch (RuntimeException error) {
            android.util.Log.w("WidgetPin", "Cannot query installed widgets", error);
            return -1;
        }
    }

    // Some launchers accept the request but never open the confirmation screen.
    private void monitorWidgetRequest(Period period, int previousCount) {
        widgetFallback = () -> {
            widgetFallback = null;
            if (isResumed() && binding != null && binding.panelWidgets.getRoot().isShown()
                    && binding.getRoot().hasWindowFocus() && widgetCount(period) <= previousCount) {
                showWidgetHelp();
            }
        };
        binding.getRoot().postDelayed(widgetFallback, 2000);
    }

    private void cancelWidgetFallback() {
        if (widgetFallback == null) return;
        binding.getRoot().removeCallbacks(widgetFallback);
        widgetFallback = null;
    }

    @Override public void onPause() {
        cancelWidgetFallback();
        super.onPause();
    }

    private void showWidgetHelp() {
        cancelWidgetFallback();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.widget_manual_title)
                .setMessage(R.string.widget_manual)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.widget_home, (dialog, which) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
                    } catch (android.content.ActivityNotFoundException | SecurityException error) {
                        Toast.makeText(requireContext(), R.string.widget_manual, Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private int fontChoice() {
        RadioGroup family = binding.panelFonts.family;
        return family.indexOfChild(family.findViewById(family.getCheckedRadioButtonId()));
    }

    private void setupFonts(Bundle state) {
        var fonts = binding.panelFonts;
        int index = PreferenceUtils.fontIndex(requireContext());
        int size = PreferenceUtils.fontPercent(requireContext());
        if (state != null && selectedMenu == R.id.menu_font) {
            index = state.getInt("font_choice", index);
            size = state.getInt("font_size", size);
        }
        fonts.family.check(fonts.family.getChildAt(index).getId());
        fonts.sizeSlider.setValue(size);
        fonts.sizeSlider.setLabelFormatter(value -> getString(R.string.font_percent, (int) value));
        fonts.family.setOnCheckedChangeListener((group, id) -> previewFont());
        fonts.sizeSlider.addOnChangeListener((slider, value, user) -> previewFont());
        fonts.reset.setOnClickListener(v -> {
            fonts.family.check(R.id.font_0);
            fonts.sizeSlider.setValue(100);
        });
        fonts.applyFont.setOnClickListener(v -> {
            PreferenceUtils.saveFont(requireContext(), fontChoice(), (int) fonts.sizeSlider.getValue());
            requireActivity().recreate();
        });
        previewFont();
    }

    private void previewFont() {
        var fonts = binding.panelFonts;
        int size = (int) fonts.sizeSlider.getValue();
        int current = PreferenceUtils.fontPercent(requireContext());
        int index = fontChoice();
        if (index < 0) return;
        String family = PreferenceUtils.fontFamily(index);
        fonts.percent.setText(getString(R.string.font_percent, size));
        fonts.sample.setTypeface(android.graphics.Typeface.create(family, android.graphics.Typeface.BOLD));
        fonts.sampleTime.setTypeface(android.graphics.Typeface.create(family, android.graphics.Typeface.NORMAL));
        fonts.sample.setTextSize(21f * size / current);
        fonts.sampleTime.setTextSize(15f * size / current);
        fonts.applyFont.setEnabled(size != current || index != PreferenceUtils.fontIndex(requireContext()));
    }

    private void setupWeekModeToggle() {
        binding.switchOffWeek.setChecked(PreferenceUtils.showOffWeek(requireContext()));
        binding.switchOffWeek.setOnCheckedChangeListener((button, checked) ->
                PreferenceUtils.setShowOffWeek(requireContext(), checked));
        boolean isWeekend = PreferenceUtils.getWeekMode(requireContext()) == PreferenceUtils.WEEK_MODE_WEEKEND;
        binding.switchWeekendMode.setChecked(isWeekend);
        binding.switchWeekendMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            int mode = isChecked ? PreferenceUtils.WEEK_MODE_WEEKEND : PreferenceUtils.WEEK_MODE_NORMAL;
            PreferenceUtils.setWeekMode(requireContext(), mode);
            Toast.makeText(requireContext(), R.string.week_mode_saved, Toast.LENGTH_SHORT).show();
        });
    }

    private void showDeleteSemesterDialog(Semester selected) {
        new MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_delete)
            .setMessage(getString(R.string.confirm_delete_semester, selected.getName()))
            .setPositiveButton(R.string.confirm_delete, (dialog, which) -> {
                viewModel.deleteSemester(selected.getId());
                Toast.makeText(requireContext(), getString(R.string.semester_deleted, selected.getName()), Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("取消", null)
            .show();
    }

    @Override
    public void onDestroyView() {
        cancelWidgetFallback();
        super.onDestroyView();
        binding = null;
    }
}

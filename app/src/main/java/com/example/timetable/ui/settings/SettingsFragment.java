package com.example.timetable.ui.settings;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.graphics.drawable.GradientDrawable;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.RadioGroup;
import com.example.timetable.MainActivity;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;

import com.example.timetable.BuildConfig;
import com.example.timetable.data.model.Semester;
import com.example.timetable.databinding.SettingsScreenBinding;
import com.example.timetable.R;
import com.example.timetable.util.ColorUtils;
import com.example.timetable.util.DateUtils;
import com.example.timetable.util.NotificationHelper;
import com.example.timetable.util.PreferenceUtils;

import java.util.Calendar;
import com.example.timetable.databinding.ItemSemesterBinding;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SettingsFragment extends Fragment {

    private SettingsScreenBinding binding;
    private int selectedMenu;
    private int menuScroll;
    private final androidx.activity.OnBackPressedCallback detailBack =
            new androidx.activity.OnBackPressedCallback(false) {
                @Override public void handleOnBackPressed() {
                    showPage(0);
                }
            };

    private void setupMenu(Bundle state) {
        selectedMenu = state == null ? 0 : state.getInt("settings_page");
        menuScroll = state == null ? 0 : state.getInt("settings_scroll");
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), detailBack);
        binding.settingsBack.setOnClickListener(v -> showPage(0));
        for (View entry : new View[]{binding.menuSemester, binding.menuWeek, binding.menuReminder,
                binding.menuDisplay, binding.menuTheme, binding.menuAbout}) {
            entry.setOnClickListener(v -> {
                menuScroll = binding.menuScroll.getScrollY();
                showPage(v.getId());
            });
        }
        showPage(selectedMenu);
    }

    private void showPage(int menuId) {
        boolean split = getResources().getBoolean(R.bool.settings_two_pane);
        if (selectedMenu != 0) {
            View previous = binding.settingsMenu.findViewById(selectedMenu);
            if (previous != null) previous.setActivated(false);
        }
        if (menuId != 0 && binding.settingsMenu.findViewById(menuId) == null) menuId = 0;
        selectedMenu = menuId;
        if (split && menuId == 0) menuId = R.id.menu_semester;
        boolean detail = menuId != 0;
        detailBack.setEnabled(detail && !split);
        binding.menuScroll.setVisibility(split || !detail ? View.VISIBLE : View.GONE);
        binding.detailScroll.setVisibility(detail ? View.VISIBLE : View.GONE);
        binding.settingsBack.setVisibility(split ? View.GONE : View.VISIBLE);
        binding.detailHeader.setVisibility(View.VISIBLE);
        binding.menuSemester.setActivated(split && menuId == R.id.menu_semester);
        binding.btnAddSemester.setVisibility(menuId == R.id.menu_semester ? View.VISIBLE : View.GONE);
        binding.panelSemester.setVisibility(menuId == R.id.menu_semester ? View.VISIBLE : View.GONE);
        binding.panelWeek.setVisibility(menuId == R.id.menu_week ? View.VISIBLE : View.GONE);
        binding.panelReminder.setVisibility(menuId == R.id.menu_reminder ? View.VISIBLE : View.GONE);
        binding.panelDisplay.setVisibility(menuId == R.id.menu_display ? View.VISIBLE : View.GONE);
        binding.panelTheme.setVisibility(menuId == R.id.menu_theme ? View.VISIBLE : View.GONE);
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

    @Override public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        // Navigation also saves a tab when leaving it. Keep detail only for recreation in Settings.
        NavDestination current = NavHostFragment.findNavController(this).getCurrentDestination();
        if (current != null && current.getId() == R.id.navigation_notifications) {
            state.putInt("settings_page", selectedMenu);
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
        android.content.Context context = requireContext().getApplicationContext();
        com.example.timetable.data.AppExecutors.getInstance().diskIO().execute(() -> {
            com.example.timetable.repository.SemesterArchive archive = new com.example.timetable.repository.SemesterArchive(context);
            String message;
            try {
                if (mode == 0) archive.copy();
                else if (mode == 1) archive.exportTo(uri);
                else archive.importFrom(uri);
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
        binding.menuTransfer.setOnClickListener(v -> new AlertDialog.Builder(requireContext())
                .setTitle("学期数据 · 复制和导入会切换至新学期")
                .setItems(new String[]{"复制当前学期", "导出当前学期及课程（JSON）", "从 JSON 新建学期"}, (dialog, choice) -> {
                    if (choice == 0) transfer(0, null);
                    else if (choice == 1) exportFile.launch("timetable.json");
                    else importFile.launch(new String[]{"application/json", "text/plain"});
                }).show());
        setupReminderSettings();
        setupThemeColorPicker();
        setupWeekModeToggle();

        // 动态设置版本号
        binding.tvAppVersion.setText(getString(R.string.app_version, BuildConfig.VERSION_NAME));
        binding.githubRepo.setOnClickListener(v -> openLink(GitHubRelease.REPOSITORY));
        binding.checkUpdates.setOnClickListener(v -> viewModel.checkUpdates());
        viewModel.getUpdate().observe(getViewLifecycleOwner(), this::showUpdate);

        binding.menuTime.setOnClickListener(v -> {
            new CourseTimeSettingsDialog().show(getParentFragmentManager(), "CourseTimeSettings");
        });

        viewModel.getAllSemesters().observe(getViewLifecycleOwner(), this::renderSemesters);
        binding.btnAddSemester.setOnClickListener(v -> AddSemesterDialog.show(this));

        viewModel.getActiveSemester().observe(getViewLifecycleOwner(), semester -> {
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
            item.btnEditSemester.setOnClickListener(v -> showEditSemesterDialog(semester));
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
        binding.tvWeekDisplay.setText("第" + autoWeek + "周");
        binding.btnWeekMinus.setOnClickListener(v -> calibrate(semester, autoWeek - 1));
        binding.btnWeekPlus.setOnClickListener(v -> calibrate(semester, autoWeek + 1));
        binding.tvAutoWeek.setText(getString(R.string.auto_week_hint, autoWeek));
    }

    private void calibrate(Semester semester, int week) {
        if (week < 1 || week > semester.getTotalWeeks()) return;
        Calendar monday = Calendar.getInstance();
        monday.setTimeInMillis(DateUtils.getNearestMonday(System.currentTimeMillis()));
        monday.add(Calendar.DATE, (1 - week) * 7);
        new AlertDialog.Builder(requireContext()).setTitle("校准第" + week + "周")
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

    @Override public void onResume() {
        super.onResume();
        if (PreferenceUtils.isReminderEnabled(requireContext())) viewModel.rescheduleReminders();
    }

    private void setupReminderSettings() {
        binding.switchReminder.setChecked(PreferenceUtils.isReminderEnabled(requireContext()));
        binding.switchReminder.setOnCheckedChangeListener((buttonView, isChecked) -> {
            PreferenceUtils.setReminderEnabled(requireContext(), isChecked);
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
        startActivity(intent);
    }

    private void bindOptions(RadioGroup group, String key) {
        int option = PreferenceUtils.appearance(requireContext(), key);
        group.check(group.getChildAt(option).getId());
        group.setOnCheckedChangeListener((buttons, id) -> {
            int index = buttons.indexOfChild(buttons.findViewById(id));
            if (index < 0 || index == PreferenceUtils.appearance(requireContext(), key)) return;
            PreferenceUtils.setAppearance(requireContext(), key, index);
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

    private void setupWeekModeToggle() {
        boolean isWeekend = PreferenceUtils.getWeekMode(requireContext()) == PreferenceUtils.WEEK_MODE_WEEKEND;
        binding.switchWeekendMode.setChecked(isWeekend);
        binding.switchWeekendMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            int mode = isChecked ? PreferenceUtils.WEEK_MODE_WEEKEND : PreferenceUtils.WEEK_MODE_NORMAL;
            PreferenceUtils.setWeekMode(requireContext(), mode);
            Toast.makeText(requireContext(), R.string.week_mode_saved, Toast.LENGTH_SHORT).show();
        });
    }

    private void showDeleteSemesterDialog(Semester selected) {
        new AlertDialog.Builder(requireContext())
            .setTitle(R.string.settings_delete)
            .setMessage(getString(R.string.confirm_delete_semester, selected.getName()))
            .setPositiveButton(R.string.confirm_delete, (dialog, which) -> {
                viewModel.deleteSemester(selected.getId());
                Toast.makeText(requireContext(), getString(R.string.semester_deleted, selected.getName()), Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("取消", null)
            .show();
    }

    /**
     * 编辑学期对话框：修改已有学期的名称、起始日期、总周数
     */
    private void showEditSemesterDialog(Semester selected) {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        builder.setTitle(R.string.edit_semester);

        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(32, 16, 32, 0);

        final EditText inputName = new EditText(requireContext());
        inputName.setText(selected.getName());
        container.addView(inputName);

        final EditText inputWeeks = new EditText(requireContext());
        inputWeeks.setHint("总教学周数");
        inputWeeks.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        inputWeeks.setText(String.valueOf(selected.getTotalWeeks()));
        container.addView(inputWeeks);

        builder.setView(container);

        // 使用数组包装以支持闭包内修改
        final long[] editedDate = {selected.getStartDate()};

        builder.setNeutralButton(getString(R.string.start_date_prefix, DateUtils.formatMondayDate(editedDate[0])), (d, w) -> {});

        builder.setPositiveButton(R.string.save, null);
        builder.setNegativeButton(R.string.cancel, null);

        AlertDialog dialog = builder.create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String name = inputName.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(requireContext(), R.string.semester_name_required, Toast.LENGTH_SHORT).show();
                return;
            }

            int weeks;
            String value = inputWeeks.getText().toString().trim();
            try { weeks = value.isEmpty() ? 16 : Integer.parseInt(value); }
            catch (NumberFormatException invalid) { weeks = 0; }
            if (weeks < 1 || weeks > 52) {
                inputWeeks.setError("请输入 1 至 52 周");
                return;
            }

            // 根据新起始日期，使用 DateUtils 重新计算当前周次
            int autoWeek = DateUtils.calculateCurrentWeek(editedDate[0], weeks);

            if (weeks < selected.getTotalWeeks()) {
                final int confirmedWeeks = weeks;
                new AlertDialog.Builder(requireContext()).setMessage("超出第 " + weeks + " 周的课程记录将保留，但不再提醒。")
                        .setNegativeButton("返回", null).setPositiveButton("继续", (d,w) -> {
                            selected.setName(name);
                            selected.setStartDate(editedDate[0]);
                            selected.setTotalWeeks(confirmedWeeks);
                            selected.setCurrentWeek(autoWeek);
                            viewModel.updateSemester(selected);
                            dialog.dismiss();
                        }).show();
                return;
            }
            selected.setName(name);
            selected.setStartDate(editedDate[0]);
            selected.setTotalWeeks(weeks);
            selected.setCurrentWeek(autoWeek);

            viewModel.updateSemester(selected);
            Toast.makeText(requireContext(), getString(R.string.semester_updated, name), Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });

        // 日期选择器：选中后自动对齐到最近的周一
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(editedDate[0]);
            DatePickerDialog datePicker = new DatePickerDialog(requireContext(),
                (view, year, month, dayOfMonth) -> {
                    Calendar c = Calendar.getInstance();
                    c.set(year, month, dayOfMonth, 0, 0, 0);
                    c.set(Calendar.MILLISECOND, 0);
                    // 使用 DateUtils 对齐到最近的周一
                    editedDate[0] = DateUtils.getNearestMonday(c.getTimeInMillis());
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
                        .setText(getString(R.string.start_date_prefix, DateUtils.formatMondayDate(editedDate[0])));
                },
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
            datePicker.show();
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

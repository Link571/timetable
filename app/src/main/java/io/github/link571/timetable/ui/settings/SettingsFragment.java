package io.github.link571.timetable.ui.settings;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.RadioGroup;
import io.github.link571.timetable.ui.widget.TimetableWidgetProvider.Period;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.databinding.SettingsScreenBinding;
import io.github.link571.timetable.R;
import io.github.link571.timetable.util.DateUtils;
import io.github.link571.timetable.util.PreferenceUtils;

import java.util.Calendar;
import io.github.link571.timetable.databinding.ItemSemesterBinding;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SettingsFragment extends Fragment {

    private final ThemeSettings theme = new ThemeSettings(this);
    private final TransferSettings transfer = new TransferSettings(this);
    private final ReminderSettings reminders = new ReminderSettings(this);
    private final AboutSettings about = new AboutSettings(this);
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
        reminders.updateReminderStatus();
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
        transfer.bind(binding, viewModel);
        getChildFragmentManager().setFragmentResultListener("backup_restored",getViewLifecycleOwner(), (key, data) -> {
            reminders.updateMinutesDisplay();
            setupWeekModeToggle();
        });
        reminders.bind(binding, viewModel);
        theme.bind(binding);
        setupFonts(savedInstanceState);
        bindWidget(binding.panelWidgets.pinToday, binding.panelWidgets.addToday, Period.TODAY);
        bindWidget(binding.panelWidgets.pinTomorrow, binding.panelWidgets.addTomorrow, Period.TOMORROW);
        bindWidget(binding.panelWidgets.pinWeek, binding.panelWidgets.addWeek, Period.WEEK);
        binding.panelWidgets.widgetHelp.setOnClickListener(v -> showWidgetHelp());

        about.bind(binding, viewModel);

        var activeTerm = viewModel.getActiveSemester();
        binding.menuSpecial.setOnClickListener(v -> {
            Semester term = activeTerm.getValue();
            if (term == null) Toast.makeText(requireContext(),"请先创建学期",Toast.LENGTH_SHORT).show();
            else new SpecialDayDialog(requireContext(), term).show();
        });
        binding.menuTime.setOnClickListener(v -> {
            new CourseTimeSettingsDialog().show(getParentFragmentManager(), "CourseTimeSettings");
        });

        viewModel.getAllSemesters().observe(getViewLifecycleOwner(), this::renderSemesters);
        binding.btnAddSemester.setOnClickListener(v -> AddSemesterDialog.show(this));

        activeTerm.observe(getViewLifecycleOwner(), semester -> {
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
                .setMessage("开学日期将调整为 " + DateUtils.formatMondayDate(monday.getTimeInMillis()) + "，课程提醒同步更新。"
                        + io.github.link571.timetable.util.SpecialDays.warning(monday.getTimeInMillis(),
                        semester.getTotalWeeks(), io.github.link571.timetable.util.SpecialDays.rules(semester)))
                .setNegativeButton("取消", null).setPositiveButton("确定", (d, w) -> {
                    semester.setCurrentWeek(week);
                    semester.setStartDate(monday.getTimeInMillis());
                    viewModel.updateSemester(semester);
                }).show();
    }

    @Override public void onStart() {
        super.onStart();
        if (PreferenceUtils.isReminderEnabled(requireContext())) viewModel.rescheduleReminders();
    }

    @Override public void onResume() {
        super.onResume();
        setupWeekModeToggle();
        reminders.updateReminderStatus();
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
        int mode = PreferenceUtils.getWeekMode(requireContext());
        binding.weekModes.setOnCheckedChangeListener(null);
        binding.weekModes.check(mode == PreferenceUtils.WEEK_MODE_NORMAL ? R.id.week_workdays
                : mode == PreferenceUtils.WEEK_MODE_WEEKEND ? R.id.week_full : R.id.week_smart);
        binding.weekModes.setOnCheckedChangeListener((group, id) -> {
            if (id == View.NO_ID) return;
            PreferenceUtils.setWeekMode(requireContext(), id == R.id.week_workdays ? PreferenceUtils.WEEK_MODE_NORMAL
                    : id == R.id.week_full ? PreferenceUtils.WEEK_MODE_WEEKEND : PreferenceUtils.WEEK_MODE_SMART);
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
        theme.unbind();
        reminders.unbind();
        about.unbind();
        binding = null;
    }
}

package com.example.timetable.ui.settings;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;

import com.example.timetable.R;
import com.example.timetable.util.PreferenceUtils;
import com.example.timetable.util.ScheduleRules;
import com.google.android.material.slider.Slider;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.util.ArrayList;

/**
 * 课程时间设置弹窗
 * 负责设置每日上午/下午/晚课节数和每节课的起止时间
 * 从 SettingsFragment 中抽取，降低单一类的复杂度
 *
 * 使用时只需调用：
 * <pre>{@code
 *   new CourseTimeSettingsDialog().show(getParentFragmentManager(), "CourseTimeSettings");
 * }</pre>
 */
public class CourseTimeSettingsDialog extends DialogFragment {

    static final String RESULT = "semester_periods";
    private int[] counts;
    private String[] times;
    private int pending = -1;
    private int editingIndex;
    private boolean editingStart;
    private AlertDialog conflictDialog;

    static CourseTimeSettingsDialog forSemester(int[] counts, String[] times) {
        Bundle args = new Bundle();
        args.putIntArray("counts", counts.clone());
        args.putStringArray("times", times.clone());
        CourseTimeSettingsDialog dialog = new CourseTimeSettingsDialog();
        dialog.setArguments(args);
        return dialog;
    }

    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putIntArray("counts", counts);
        out.putStringArray("times", times);
        out.putInt("pending", pending);
        out.putInt("editingIndex", editingIndex);
        out.putBoolean("editingStart", editingStart);
    }

    // 时间按钮引用列表（按全局节次索引排列）
    private final ArrayList<TextView> startBtnList = new ArrayList<>();
    private final ArrayList<TextView> endBtnList = new ArrayList<>();
    // 每个时段的时间编辑行容器
    private final LinearLayout[] sectionTimeContainers = new LinearLayout[3];

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Context context = requireContext();
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(R.string.course_time_title);

        Bundle initial = savedInstanceState == null ? getArguments() : savedInstanceState;
        counts = initial == null ? PreferenceUtils.getPeriodCounts(context) : initial.getIntArray("counts").clone();
        times = initial == null ? PreferenceUtils.getPeriodTimes(context) : initial.getStringArray("times").clone();
        if (savedInstanceState != null) {
            pending = savedInstanceState.getInt("pending", -1);
            editingIndex = savedInstanceState.getInt("editingIndex");
            editingStart = savedInstanceState.getBoolean("editingStart");
            MaterialTimePicker restored = (MaterialTimePicker) getChildFragmentManager().findFragmentByTag("time_picker");
            if (restored != null) bindPicker(restored);
        }

        float density = getResources().getDisplayMetrics().density;

        ScrollView scrollView = new ScrollView(context);
        LinearLayout rootLayout = new LinearLayout(context);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setPadding((int) (28 * density), (int) (20 * density),
            (int) (28 * density), (int) (24 * density));

        String[] sectionTitles = {
            getString(R.string.section_morning),
            getString(R.string.section_afternoon),
            getString(R.string.section_evening)
        };
        TextView hint = new TextView(context);
        hint.setText(getString(R.string.period_hint, ScheduleRules.LESSON_MINUTES, ScheduleRules.BREAK_MINUTES));
        hint.setTextColor(context.getColor(R.color.text_secondary));
        rootLayout.addView(hint);

        for (int sec = 0; sec < 3; sec++) {


            // 区块标题
            TextView secTitle = new TextView(context);
            secTitle.setText(sectionTitles[sec]);
            secTitle.setTextSize(17);
            secTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            secTitle.setTextColor(context.getColor(R.color.text_primary));
            secTitle.setPadding(0, (int) (12 * density), 0, (int) (8 * density));
            rootLayout.addView(secTitle);

            // 节数滑块行：标签 + Slider + 数量显示
            LinearLayout sliderRow = createSliderRow(context, sec, density);
            rootLayout.addView(sliderRow);

            // 节次时间编辑容器
            LinearLayout timeContainer = new LinearLayout(context);
            timeContainer.setOrientation(LinearLayout.VERTICAL);
            timeContainer.setPadding((int) (4 * density), (int) (4 * density),
                (int) (4 * density), (int) (4 * density));
            sectionTimeContainers[sec] = timeContainer;
            rootLayout.addView(timeContainer);

            // 区块间分隔线
            if (sec < 2) {
                View divider = new View(context);
                LinearLayout.LayoutParams divParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, (int) (1 * density));
                divParams.setMargins(0, (int) (10 * density), 0, (int) (14 * density));
                divider.setLayoutParams(divParams);
                divider.setBackgroundColor(0x1E000000);
                rootLayout.addView(divider);
            }
        }

        // 初始渲染时间行
        refreshSectionRows(density);

        scrollView.addView(rootLayout);
        builder.setView(scrollView);

        builder.setPositiveButton(R.string.save, null);
        builder.setNegativeButton(R.string.cancel, null);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> save());
            if (pending >= 0) askToReschedule(pending);
        });
        return dialog;
    }

    private void save() {
        int invalid = ScheduleRules.invalidPeriod(times);
        if (invalid != 0) {
            int index = invalid - 1;
            if (index > 0 && ScheduleRules.overlapsNext(times, index - 1)) {
                askToReschedule(index - 1);
            } else {
                Toast.makeText(requireContext(), getString(R.string.invalid_period, invalid), Toast.LENGTH_LONG).show();
                startBtnList.get(index).requestFocus();
            }
            return;
        }
        if (getArguments() != null) {
            Bundle result = new Bundle();
            result.putIntArray("counts", counts.clone());
            result.putStringArray("times", times.clone());
            getParentFragmentManager().setFragmentResult(RESULT, result);
            dismiss();
            return;
        }
        if (times.length < PreferenceUtils.getTotalPeriodCount(requireContext())) {
            new AlertDialog.Builder(requireContext()).setMessage("减少节次后，超出范围的课程将保留在课程列表中，暂停显示和提醒。")
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton("继续", (d,w) -> saveActive()).show();
        } else saveActive();
    }

    private void saveActive() {
        PreferenceUtils.saveSchedule(requireContext(), counts, times);
        dismiss();
    }

    /**
     * 创建节数滑块行（标签 + Slider + 数量显示）
     */
    private LinearLayout createSliderRow(Context context, int sectionIndex, float density) {
        LinearLayout sliderRow = new LinearLayout(context);
        sliderRow.setOrientation(LinearLayout.HORIZONTAL);
        sliderRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        sliderRow.setPadding(0, 0, 0, (int) (8 * density));

        TextView tvLabel = new TextView(context);
        tvLabel.setText(R.string.period_count_label);
        tvLabel.setTextSize(14);
        tvLabel.setTextColor(context.getColor(R.color.text_secondary));
        sliderRow.addView(tvLabel);

        Slider slider = new Slider(context);
        slider.setValueFrom(1);
        slider.setValueTo(10);
        slider.setStepSize(1);
        slider.setValue(counts[sectionIndex]);
        LinearLayout.LayoutParams sliderParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        sliderParams.setMargins((int) (12 * density), 0, (int) (12 * density), 0);
        slider.setLayoutParams(sliderParams);

        TextView tvCount = new TextView(context);
        tvCount.setText(String.valueOf(counts[sectionIndex]));
        tvCount.setTextSize(16);
        tvCount.setTypeface(null, android.graphics.Typeface.BOLD);
        tvCount.setTextColor(context.getColor(R.color.text_primary));
        tvCount.setGravity(android.view.Gravity.CENTER);
        tvCount.setMinWidth((int) (32 * density));
        sliderRow.addView(slider);
        sliderRow.addView(tvCount);

        slider.addOnChangeListener((s, value, fromUser) -> {
            int newCount = (int) value;
            if (newCount == counts[sectionIndex]) return;
            int offset = 0;
            for (int section = 0; section < sectionIndex; section++) offset += counts[section];
            int oldCount = counts[sectionIndex];
            String[] updated = new String[times.length + newCount - oldCount];
            int keep = offset + Math.min(oldCount, newCount);
            System.arraycopy(times, 0, updated, 0, keep);
            System.arraycopy(times, offset + oldCount, updated, offset + newCount, times.length - offset - oldCount);
            for (int i = keep; i < offset + newCount; i++) {
                updated[i] = ScheduleRules.defaultPeriod(ScheduleRules.end(updated[i - 1]) + ScheduleRules.BREAK_MINUTES);
                if (updated[i] == null) {
                    s.setValue(oldCount);
                    Toast.makeText(context, R.string.period_overflow, Toast.LENGTH_LONG).show();
                    return;
                }
            }
            times = updated;
            counts[sectionIndex] = newCount;
            tvCount.setText(String.valueOf(newCount));
            refreshSectionRows(density);
        });

        return sliderRow;
    }

    private void refreshSectionRows(float density) {
        Context context = requireContext();
        startBtnList.clear();
        endBtnList.clear();

        String[] sectionLabels = {"上午", "下午", "晚课"};
        int periodIdx = 0;

        for (int sec = 0; sec < 3; sec++) {
            LinearLayout container = sectionTimeContainers[sec];
            container.removeAllViews();

            for (int local = 0; local < counts[sec]; local++) {
                final int globalIdx = periodIdx + local;
                String label = sectionLabels[sec] + "第" + (local + 1) + "节";
                String timeStr = times[globalIdx];
                String[] parts = timeStr.split("-");
                final String startTime = parts.length > 0 ? parts[0] : "08:00";
                final String endTime = parts.length > 1 ? parts[1] : "08:45";

                // 行布局：标签 + 开始时间 + 分隔符 + 结束时间
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setPadding(0, (int) (4 * density), 0, (int) (4 * density));

                // 节次标签
                TextView labelView = new TextView(context);
                labelView.setText(label);
                labelView.setTextSize(13);
                labelView.setTextColor(context.getColor(R.color.text_secondary));
                LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    (int) (80 * density), LinearLayout.LayoutParams.WRAP_CONTENT);
                labelView.setLayoutParams(labelParams);

                // 开始时间按钮
                TextView btnStart = createTimeButton(context, startTime, density);
                btnStart.setOnClickListener(v -> showTimePicker(globalIdx, true));

                // 分隔符
                TextView sep = new TextView(context);
                sep.setText("—");
                sep.setTextSize(14);
                sep.setTextColor(context.getColor(R.color.text_secondary));
                sep.setGravity(android.view.Gravity.CENTER);
                sep.setPadding((int) (4 * density), 0, (int) (4 * density), 0);

                // 结束时间按钮
                TextView btnEnd = createTimeButton(context, endTime, density);
                btnEnd.setOnClickListener(v -> showTimePicker(globalIdx, false));

                row.addView(labelView);
                row.addView(btnStart);
                row.addView(sep);
                row.addView(btnEnd);
                container.addView(row);

                startBtnList.add(btnStart);
                endBtnList.add(btnEnd);
            }
            periodIdx += counts[sec];
        }
    }

    /**
     * 创建时间显示按钮：浅圆角 + 浅灰边框 + 按压高亮反馈
     */
    private TextView createTimeButton(Context context, String time, float density) {
        TextView btn = new TextView(context);
        btn.setText(time);
        btn.setTextSize(14);
        btn.setTextColor(context.getColor(R.color.text_primary));
        btn.setGravity(android.view.Gravity.CENTER);
        btn.setClickable(true);
        btn.setFocusable(true);
        int pad = (int) (8 * density);
        btn.setPadding(pad, pad, pad, pad);

        GradientDrawable normalBg = new GradientDrawable();
        normalBg.setShape(GradientDrawable.RECTANGLE);
        normalBg.setCornerRadius(8 * density);
        normalBg.setColor(context.getColor(R.color.surface_light));
        normalBg.setStroke((int) (1 * density), 0xFFDDDDDD);

        GradientDrawable pressedBg = new GradientDrawable();
        pressedBg.setShape(GradientDrawable.RECTANGLE);
        pressedBg.setCornerRadius(8 * density);
        pressedBg.setColor(context.getColor(R.color.surface_tint));
        pressedBg.setStroke((int) (1.5f * density), 0xFFBBBBBB);

        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_pressed}, pressedBg);
        sld.addState(new int[]{}, normalBg);
        btn.setBackground(sld);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        btn.setLayoutParams(params);
        return btn;
    }

    private void showTimePicker(int index, boolean start) {
        int selected = start ? ScheduleRules.start(times[index]) : ScheduleRules.end(times[index]);
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_24H)
                .setHour(Math.max(0, selected) / 60)
                .setMinute(Math.max(0, selected) % 60)
                .setTitleText(getString(start ? R.string.period_start : R.string.period_end, index + 1))
                .build();
        editingIndex = index;
        editingStart = start;
        bindPicker(picker);
        picker.show(getChildFragmentManager(), "time_picker");
    }

    private void bindPicker(MaterialTimePicker picker) {
        picker.addOnPositiveButtonClickListener(v ->
                changeTime(editingIndex, editingStart, picker.getHour() * 60 + picker.getMinute()));
    }

    @Override public void onDestroyView() {
        if (conflictDialog != null) {
            conflictDialog.dismiss();
            conflictDialog = null;
        }
        super.onDestroyView();
    }

    private void changeTime(int index, boolean start, int minutes) {
        String edited = ScheduleRules.editPeriod(times[index], start, minutes);
        if (edited == null) {
            Toast.makeText(requireContext(), start ? R.string.period_overflow : R.string.invalid_end, Toast.LENGTH_LONG).show();
            return;
        }
        if (index > 0 && ScheduleRules.start(edited) < ScheduleRules.end(times[index - 1])) {
            Toast.makeText(requireContext(), R.string.overlaps_previous, Toast.LENGTH_LONG).show();
            return;
        }
        times[index] = edited;
        updateRow(index);
        if (ScheduleRules.overlapsNext(times, index)) askToReschedule(index);
    }

    private void updateRow(int i) {
        String[] pair = times[i].split("-");
        startBtnList.get(i).setText(pair[0]);
        endBtnList.get(i).setText(pair[1]);
    }

    private void askToReschedule(int index) {
        int sectionEnd = ScheduleRules.sectionEnd(counts, index);
        String[] proposal = ScheduleRules.rescheduleAfter(times, index, sectionEnd);
        if (proposal == null) {
            pending = -1;
            String reason = sectionEnd < times.length
                    ? getString(R.string.period_section_conflict, times[sectionEnd].split("-")[0])
                    : getString(R.string.period_overflow);
            conflictDialog = new AlertDialog.Builder(requireContext()).setTitle(R.string.conflict_title)
                    .setMessage(reason).setPositiveButton(R.string.manual_adjust_period, null).show();
            return;
        }
        pending = index;
        String message = getString(R.string.period_correction, index + 1, index + 2,
                times[index + 1], proposal[index + 1], ScheduleRules.BREAK_MINUTES,
                ScheduleRules.LESSON_MINUTES, proposal[sectionEnd - 1]);
        conflictDialog = new AlertDialog.Builder(requireContext()).setTitle(R.string.conflict_title)
                .setMessage(message)
                .setPositiveButton(R.string.auto_correct_period, (d, w) -> {
                    pending = -1;
                    times = proposal;
                    for (int i = index + 1; i < sectionEnd; i++) updateRow(i);
                })
                .setNegativeButton(R.string.manual_adjust_period, (d,w) -> pending = -1)
                .setOnCancelListener(d -> pending = -1).show();
    }
}

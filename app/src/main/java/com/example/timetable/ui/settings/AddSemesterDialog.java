package com.example.timetable.ui.settings;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import com.example.timetable.util.PreferenceUtils;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.timetable.R;
import com.example.timetable.data.model.Semester;
import com.example.timetable.util.DateUtils;

import java.util.Calendar;

/** Keep first-run setup inside the originating tab, outside the navigation back stack. */
public class AddSemesterDialog extends DialogFragment {
    private static final String TAG = "addSemester";
    private long startDate;
    private int[] counts;
    private String[] times;
    private EditText inputName;
    private EditText inputWeeks;

    public static void show(Fragment owner) {
        if (owner.getChildFragmentManager().findFragmentByTag(TAG) == null) {
            new AddSemesterDialog().show(owner.getChildFragmentManager(), TAG);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("date", startDate);
        state.putIntArray("counts", counts);
        state.putStringArray("times", times);
        state.putString("name", inputName.getText().toString());
        state.putString("weeks", inputWeeks.getText().toString());
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle state) {
        SettingsViewModel viewModel = new ViewModelProvider(this).get(SettingsViewModel.class);
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        builder.setTitle(R.string.add_semester);

        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(32, 16, 32, 0);

        inputName = new EditText(requireContext());
        inputName.setHint(R.string.semester_name_hint);
        container.addView(inputName);

        inputWeeks = new EditText(requireContext());
        inputWeeks.setHint(R.string.total_weeks_hint);
        inputWeeks.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        container.addView(inputWeeks);

        counts = state == null ? new int[]{5, 5, 2} : state.getIntArray("counts");
        times = state == null ? PreferenceUtils.DEFAULT_PERIOD_TIMES.clone() : state.getStringArray("times");
        Button periods = new Button(requireContext());
        periods.setText(getString(R.string.semester_periods, times.length));
        container.addView(periods);
        getChildFragmentManager().setFragmentResultListener(CourseTimeSettingsDialog.RESULT, this, (key, result) -> {
            counts = result.getIntArray("counts");
            times = result.getStringArray("times");
            periods.setText(getString(R.string.semester_periods, times.length));
        });
        periods.setOnClickListener(v -> CourseTimeSettingsDialog.forSemester(counts, times)
                .show(getChildFragmentManager(), "semesterTimes"));
        builder.setView(container);

        if (state != null) {
            startDate = state.getLong("date");
            inputName.setText(state.getString("name"));
            inputWeeks.setText(state.getString("weeks"));
        }
        builder.setNeutralButton(R.string.select_start_date, null);
        builder.setPositiveButton(R.string.save, null);
        builder.setNegativeButton(R.string.cancel, null);

        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(ignored -> {
            if (startDate != 0) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setText(
                        getString(R.string.start_date_prefix, DateUtils.formatMondayDate(startDate)));
            }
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

                // 如果未选择日期，默认使用最近的周一作为起始日
                if (startDate == 0) {
                    startDate = DateUtils.getNearestMonday(System.currentTimeMillis());
                }

                Semester semester = new Semester();
                semester.setName(name);
                semester.setStartDate(startDate);
                semester.setTotalWeeks(weeks);
                // 使用 DateUtils 根据日期自动计算当前周次
                semester.setCurrentWeek(DateUtils.calculateCurrentWeek(startDate, weeks));

                viewModel.addSemester(semester, counts, times);
                Toast.makeText(requireContext(), getString(R.string.semester_added, name), Toast.LENGTH_SHORT).show();
                dismiss();
            });

            // 日期选择器：选中后自动对齐到最近的周一
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                Calendar cal = Calendar.getInstance();
                DatePickerDialog datePicker = new DatePickerDialog(requireContext(),
                    (view, year, month, dayOfMonth) -> {
                        Calendar c = Calendar.getInstance();
                        c.set(year, month, dayOfMonth, 0, 0, 0);
                        c.set(Calendar.MILLISECOND, 0);
                        // 使用 DateUtils 对齐到最近的周一
                        startDate = DateUtils.getNearestMonday(c.getTimeInMillis());
                        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
                            .setText(getString(R.string.start_date_prefix, DateUtils.formatMondayDate(startDate)));
                    },
                    cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
                datePicker.show();
            });
        });
        return dialog;
    }
}

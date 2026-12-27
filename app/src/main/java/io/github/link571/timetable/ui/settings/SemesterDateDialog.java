package io.github.link571.timetable.ui.settings;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;

import io.github.link571.timetable.R;
import io.github.link571.timetable.databinding.DialogSemesterDateBinding;
import io.github.link571.timetable.util.DateUtils;
import com.google.android.material.color.MaterialColors;

import java.util.Calendar;

public class SemesterDateDialog extends SemesterDialog {
    static final String RESULT = "semester_monday";
    private DialogSemesterDateBinding binding;
    private final Calendar selected = Calendar.getInstance();
    private static final int FIRST_YEAR = 1900;
    private static final int LAST_YEAR = 2100;

    static SemesterDateDialog forDate(long date) {
        Bundle args = new Bundle();
        args.putLong("date", date);
        SemesterDateDialog dialog = new SemesterDateDialog();
        dialog.setArguments(args);
        return dialog;
    }

    @Override public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("date", selected.getTimeInMillis());
        state.putInt("year", FIRST_YEAR + binding.year.getSelectedItemPosition());
        state.putInt("month", binding.month.getSelectedItemPosition());
    }

    @Override public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup parent, Bundle state) {
        binding = DialogSemesterDateBinding.inflate(inflater, parent, false);
        selected.setTimeInMillis(DateUtils.getNearestMonday((state == null ? requireArguments() : state).getLong("date")));
        int year = state == null ? selected.get(Calendar.YEAR) : state.getInt("year");
        int month = state == null ? selected.get(Calendar.MONTH) : state.getInt("month");
        setupSpinner(binding.year, FIRST_YEAR, LAST_YEAR, Math.min(LAST_YEAR, Math.max(FIRST_YEAR, year)),
                R.string.date_year);
        setupSpinner(binding.month, 1, 12, month + 1, R.string.date_month);
        binding.thisWeek.setOnClickListener(v -> {
            selected.setTimeInMillis(DateUtils.getNearestMonday(System.currentTimeMillis()));
            binding.year.setSelection(selected.get(Calendar.YEAR) - FIRST_YEAR);
            binding.month.setSelection(selected.get(Calendar.MONTH));
            render();
        });
        binding.cancel.setOnClickListener(v -> dismiss());
        binding.confirmDate.setOnClickListener(v -> {
            Bundle result = new Bundle();
            result.putLong("date", selected.getTimeInMillis());
            getParentFragmentManager().setFragmentResult(RESULT, result);
            dismiss();
        });
        render();
        return binding.getRoot();
    }

    private void setupSpinner(Spinner spinner, int first, int last, int initial, int format) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        adapter.setNotifyOnChange(false);
        for (int i = first; i <= last; i++) adapter.add(getString(format, i));
        spinner.setAdapter(adapter);
        spinner.setSelection(initial - first);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (binding != null) render();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private String label(Calendar monday) {
        return getString(R.string.date_selected, monday.get(Calendar.YEAR),
                monday.get(Calendar.MONTH) + 1, monday.get(Calendar.DAY_OF_MONTH));
    }

    private void render() {
        int month = binding.month.getSelectedItemPosition();
        Calendar day = Calendar.getInstance();
        day.clear();
        day.set(FIRST_YEAR + binding.year.getSelectedItemPosition(), month, 1);
        day.setTimeInMillis(DateUtils.getNearestMonday(day.getTimeInMillis()));
        binding.selection.setText(label(selected));
        binding.calendarRows.removeAllViews();
        LinearLayout header = addRow();
        for (String title : getResources().getStringArray(R.array.semester_weekdays)) {
            addCell(header, title, R.color.text_secondary);
        }
        // A whole week is one target, including weeks that cross month or year boundaries.
        do {
            long monday = day.getTimeInMillis();
            LinearLayout row = addRow();
            row.setContentDescription(label(day));
            row.setFocusable(true);
            row.setSelected(monday == selected.getTimeInMillis());
            row.setOnClickListener(v -> {
                selected.setTimeInMillis(monday);
                render();
            });
            if (row.isSelected()) row.setBackgroundResource(R.drawable.course_pill);
            for (int i = 0; i < 7; i++) {
                TextView cell = addCell(row, String.valueOf(day.get(Calendar.DAY_OF_MONTH)),
                        day.get(Calendar.MONTH) == month ? R.color.text_primary : R.color.text_secondary);
                if (row.isSelected()) {
                    cell.setTextColor(MaterialColors.getColor(row, androidx.appcompat.R.attr.colorPrimary));
                    cell.setTypeface(null, Typeface.BOLD);
                }
                day.add(Calendar.DAY_OF_MONTH, 1);
            }
        } while (day.get(Calendar.MONTH) == month);
    }

    private LinearLayout addRow() {
        LinearLayout row = new LinearLayout(requireContext());
        binding.calendarRows.addView(row, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        return row;
    }

    private TextView addCell(LinearLayout row, String value, int color) {
        TextView cell = new TextView(requireContext());
        cell.setGravity(Gravity.CENTER);
        cell.setText(value);
        cell.setTextSize(15);
        cell.setTextColor(requireContext().getColor(color));
        cell.setMinHeight(Math.round((row.isClickable() ? 48 : 32) * getResources().getDisplayMetrics().density));
        row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return cell;
    }

    @Override public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

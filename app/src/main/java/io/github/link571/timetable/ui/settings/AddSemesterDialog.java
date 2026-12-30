package io.github.link571.timetable.ui.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import io.github.link571.timetable.R;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.databinding.DialogSemesterBinding;
import io.github.link571.timetable.util.DateUtils;
import io.github.link571.timetable.util.PreferenceUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Shared semester form, hosted by whichever tab opened it. */
public class AddSemesterDialog extends SemesterDialog {
    private static final String TAG = "addSemester";
    private static final String DATE_PICKER = "semesterDate";
    private DialogSemesterBinding binding;
    private long startDate;
    private int[] counts;
    private String[] times;

    public static void show(Fragment owner) {
        edit(owner, null);
    }

    public static void edit(Fragment owner, @Nullable Semester term) {
        if (owner.getChildFragmentManager().findFragmentByTag(TAG) != null) return;
        AddSemesterDialog form = new AddSemesterDialog();
        Bundle args = new Bundle();
        if (term != null) {
            args.putInt("id", term.getId());
            args.putString("name", term.getName());
            args.putLong("date", term.getStartDate());
            args.putInt("weeks", term.getTotalWeeks());
            args.putString("special", term.specialDaysJson);
            args.putBoolean("active", term.isActive());
        }
        form.setArguments(args);
        form.show(owner.getChildFragmentManager(), TAG);
    }

    @Override public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("date", startDate);
        state.putIntArray("counts", counts);
        state.putStringArray("times", times);
    }

    @Override public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup parent, Bundle state) {
        binding = DialogSemesterBinding.inflate(inflater, parent, false);
        Bundle args = requireArguments();
        boolean editing = args.containsKey("id");
        startDate = (state == null ? args : state).getLong("date",
                DateUtils.getNearestMonday(System.currentTimeMillis()));
        counts = state == null ? new int[]{5, 5, 2} : state.getIntArray("counts");
        times = state == null ? PreferenceUtils.DEFAULT_PERIOD_TIMES.clone() : state.getStringArray("times");
        binding.termOptions.setClipToOutline(true);
        binding.title.setText(editing ? R.string.edit_semester : R.string.add_semester);
        binding.name.setText(args.getString("name", ""));
        binding.weeks.setText(String.valueOf(args.getInt("weeks", 16)));
        binding.divider.setVisibility(editing ? View.GONE : View.VISIBLE);
        binding.periods.setVisibility(editing ? View.GONE : View.VISIBLE);
        binding.date.setOnClickListener(v -> SemesterDateDialog.forDate(startDate)
                .show(getChildFragmentManager(), DATE_PICKER));
        binding.periods.setOnClickListener(v -> CourseTimeSettingsDialog.forSemester(counts, times)
                .show(getChildFragmentManager(), "semesterTimes"));
        binding.cancel.setOnClickListener(v -> dismiss());
        binding.getRoot().findViewById(android.R.id.button1).setOnClickListener(v -> save());
        refreshSummary();
        return binding.getRoot();
    }

    @Override public void onViewCreated(@NonNull View view, Bundle state) {
        getChildFragmentManager().setFragmentResultListener(CourseTimeSettingsDialog.RESULT,
                getViewLifecycleOwner(), (key, result) -> {
                    counts = result.getIntArray("counts");
                    times = result.getStringArray("times");
                    refreshSummary();
                });
        getChildFragmentManager().setFragmentResultListener(SemesterDateDialog.RESULT,
                getViewLifecycleOwner(), (key, result) -> {
                    startDate = result.getLong("date");
                    refreshSummary();
                });
    }

    private void refreshSummary() {
        binding.dateInfo.setText(DateUtils.formatMondayDate(startDate));
        binding.periodsInfo.setText(getString(R.string.semester_period_summary, counts[0], counts[1], counts[2]));
    }

    private void save() {
        String name = binding.name.getText().toString().trim();
        if (name.isEmpty()) {
            binding.name.setError(getString(R.string.semester_name_required));
            binding.name.requestFocus();
            return;
        }
        String value = binding.weeks.getText().toString().trim();
        int weeks;
        try { weeks = value.isEmpty() ? 16 : Integer.parseInt(value); }
        catch (NumberFormatException invalid) { weeks = 0; }
        if (weeks < 1 || weeks > 52) {
            binding.weeks.setError(getString(R.string.semester_week_range));
            binding.weeks.requestFocus();
            return;
        }
        Semester term = new Semester();
        term.setName(name);
        term.setStartDate(startDate);
        term.setTotalWeeks(weeks);
        term.setCurrentWeek(DateUtils.calculateCurrentWeek(startDate, weeks));
        Bundle args = requireArguments();
        term.setId(args.getInt("id"));
        term.setActive(args.getBoolean("active"));
        String warning = weeks < args.getInt("weeks") ? getString(R.string.semester_shorten, weeks) : "";
        if (args.containsKey("id") && (weeks != args.getInt("weeks") || startDate != args.getLong("date"))) {
            term.specialDaysJson = args.getString("special");
            warning += io.github.link571.timetable.util.SpecialDays.warning(startDate, weeks,
                    io.github.link571.timetable.util.SpecialDays.rules(term));
        }
        if (!warning.isEmpty()) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setMessage(warning.trim())
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.semester_continue, (d, w) -> persist(term)).show();
        } else persist(term);
    }

    private void persist(Semester term) {
        SettingsViewModel model = new ViewModelProvider(this).get(SettingsViewModel.class);
        boolean editing = requireArguments().containsKey("id");
        if (editing) model.updateSemester(term);
        else model.addSemester(term, counts, times);
        Toast.makeText(requireContext(), getString(editing ? R.string.semester_updated : R.string.semester_added,
                term.getName()), Toast.LENGTH_SHORT).show();
        dismiss();
    }

    @Override public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

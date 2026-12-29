package io.github.link571.timetable.ui.settings;

import android.app.Application;
import android.app.Dialog;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import io.github.link571.timetable.R;
import io.github.link571.timetable.data.AppExecutors;
import io.github.link571.timetable.repository.ArchiveReview;
import io.github.link571.timetable.repository.FullBackup;
import io.github.link571.timetable.repository.SemesterArchive;
import io.github.link571.timetable.util.DateUtils;
import io.github.link571.timetable.util.PreferenceUtils;
import java.util.ArrayList;
import java.util.List;

/** Keep the draft out of saved-state bundles (archives can be several MiB). */
public final class ArchiveDialog extends DialogFragment {
    public static ArchiveDialog backup(Uri file) {
        ArchiveDialog dialog = open(file);
        dialog.requireArguments().putBoolean("backup", true);
        return dialog;
    }

    public static ArchiveDialog open(Uri file) {
        ArchiveDialog dialog = new ArchiveDialog();
        Bundle args = new Bundle();
        args.putParcelable("file", file);
        dialog.setArguments(args);
        return dialog;
    }

    public static final class Model extends AndroidViewModel {
        final SemesterArchive archive;
        final MutableLiveData<ArchiveReview> review = new MutableLiveData<>();
        final MutableLiveData<String> finished = new MutableLiveData<>();
        SemesterArchive.Preview draft;
        int[] counts;
        String[] times;
        boolean started, saving;
        boolean expandWeekends;
        FullBackup.Plan backup;
        boolean restorePreferences;

        public Model(Application app) {
            super(app);
            archive = new SemesterArchive(app);
            counts = PreferenceUtils.getPeriodCounts(app);
            times = PreferenceUtils.getPeriodTimes(app);
        }

        void load(Uri file, boolean full) {
            if (started) return;
            started = true;
            AppExecutors.getInstance().diskIO().execute(() -> {
                try {
                    if (full) {
                        backup = new FullBackup(getApplication()).read(file);
                        draft = backup.active();
                    } else draft = archive.importFrom(file);
                    if (draft.times != null) {
                        times = draft.times;
                        counts = draft.counts;
                    }
                    review.postValue(check());
                } catch (Exception e) {
                    finished.postValue("无法读取课表，请检查文件格式、开学日期和读取权限");
                }
            });
        }

        ArchiveReview check() {
            return ArchiveReview.check(draft.courses, draft.term.getTotalWeeks(), times.length);
        }

        void save(boolean confirmed) {
            if (saving) return;
            saving = true;
            AppExecutors.getInstance().diskIO().execute(() -> {
                try {
                    if (backup == null) archive.restore(draft, counts, times, confirmed);
                    else new FullBackup(getApplication()).restore(backup, restorePreferences, confirmed);
                    if (expandWeekends && !(backup != null && restorePreferences && backup.leadMinutes > 0))
                        PreferenceUtils.setWeekMode(getApplication(), PreferenceUtils.WEEK_MODE_SMART);
                    finished.postValue(backup == null ? "已导入并切换至新学期"
                            : "已恢复全部学期，请在上课提醒中复核通知和闹钟权限");
                } catch (RuntimeException error) {
                    finished.postValue("导入失败，请检查课表和作息设置");
                }
            });
        }
    }

    private Model model;
    private TextView summary, explanation;
    private Button date, periods, expand;
    private ListView list;
    private CheckBox keep, weekends, preferences;

    @NonNull @Override public Dialog onCreateDialog(Bundle state) {
        model = new ViewModelProvider(this).get(Model.class);
        list = new ListView(requireContext());
        list.setId(android.R.id.list);
        LinearLayout header = new LinearLayout(requireContext());
        header.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        header.setPadding(pad, pad/2, pad, pad/2);
        list.addHeaderView(header, null, false);
        list.setAdapter(new ArrayAdapter<String>(requireContext(), android.R.layout.simple_list_item_1));
        summary = new TextView(requireContext());
        summary.setText("正在读取课表…");
        summary.setTextSize(16);
        header.addView(summary);
        date = button(header, v -> SemesterDateDialog.forDate(model.draft.term.getStartDate())
                .show(getChildFragmentManager(), "date"));
        periods = button(header, v -> CourseTimeSettingsDialog.forSemester(model.counts, model.times)
                .show(getChildFragmentManager(), "periods"));
        expand = button(header, v -> {
            model.draft.term.setTotalWeeks(model.review.getValue().requiredWeeks);
            refresh();
        });
        weekends = new CheckBox(requireContext());
        weekends.setVisibility(View.GONE);
        weekends.setChecked(model.expandWeekends);
        weekends.setOnCheckedChangeListener((v, checked) -> model.expandWeekends = checked);
        header.addView(weekends);
        preferences = new CheckBox(requireContext());
        preferences.setVisibility(View.GONE);
        preferences.setText("恢复提醒提前量、周末及非本周课程显示偏好");
        preferences.setChecked(model.restorePreferences);
        weekends.setEnabled(!model.restorePreferences);
        preferences.setOnCheckedChangeListener((v, checked) -> {
            model.restorePreferences = checked;
            weekends.setEnabled(!checked);
            if (checked) weekends.setChecked(false);
        });
        header.addView(preferences);
        explanation = new TextView(requireContext());
        header.addView(explanation);
        keep = new CheckBox(requireContext());
        keep.setVisibility(View.GONE);
        keep.setText("已核对，保留所有安排（含越界或冲突）");
        keep.setOnCheckedChangeListener((v, checked) -> updateConfirm());
        header.addView(keep);
        list.setOnItemClickListener((parent, view, index, id) -> {
            if (model.backup != null) return;
            ArchiveReview.Issue row = (ArchiveReview.Issue) parent.getItemAtPosition(index);
            if (row == null || model.saving) return;
            if (row.invalidSpan && row.outside.isEmpty()) periods.performClick();
            else editWeeks(row);
        });
        getChildFragmentManager().setFragmentResultListener(CourseTimeSettingsDialog.RESULT, this, (key,b) -> {
            model.counts = b.getIntArray("counts");
            model.times = b.getStringArray("times");
            refresh();
        });
        getChildFragmentManager().setFragmentResultListener(SemesterDateDialog.RESULT, this, (key,b) -> {
            if (model.draft == null) return;
            model.draft.term.setStartDate(b.getLong("date"));
            model.draft.legacy = false;
            refresh();
        });
        model.review.observe(this, this::render);
        model.finished.observe(this, message -> {
            if (model.backup != null && model.saving)
                getParentFragmentManager().setFragmentResult("backup_restored", new Bundle());
            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
            dismissAllowingStateLoss();
        });
        model.load(requireArguments().getParcelable("file"), requireArguments().getBoolean("backup"));
        return new MaterialAlertDialogBuilder(requireContext()).setTitle("导入预览")
                .setView(list).setNegativeButton("取消", null)
                .setPositiveButton("确认导入", null).create();
    }

    private Button button(LinearLayout header, View.OnClickListener action) {
        Button button = new Button(requireContext());
        button.setVisibility(View.GONE);
        button.setOnClickListener(action);
        header.addView(button);
        return button;
    }

    @Override public void onStart() {
        super.onStart();
        AlertDialog dialog = (AlertDialog) requireDialog();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            model.save(keep.isChecked());
            updateConfirm();
        });
        updateConfirm();
    }

    private void updateConfirm() {
        AlertDialog dialog = (AlertDialog) getDialog();
        if (dialog == null || !dialog.isShowing()) return;
        ArchiveReview review = model.review.getValue();
        setCancelable(!model.saving);
        list.setEnabled(!model.saving);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(!model.saving);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!model.saving && review != null
                && ((model.backup == null ? review.issues.isEmpty() : model.backup.warnings == 0) || keep.isChecked()));
    }

    private void refresh() {
        if (model.draft != null) model.review.setValue(model.check());
    }

    private void render(ArchiveReview review) {
        SemesterArchive.Preview draft = model.draft;
        int weeks = draft.term.getTotalWeeks();
        summary.setText(getString(R.string.archive_summary, draft.term.getName(), weeks, draft.courses.size(),
                draft.legacy ? "\n" + getString(R.string.archive_legacy_hint) : ""));
        if (draft.times == null) summary.append("\n文件未含作息，默认沿用本机当前作息。");
        if (!draft.hasRules) summary.append("\n文件未含特殊日期。");
        else if (!draft.rules.isEmpty()) summary.append("\n特殊日期 " + draft.rules.size() + " 条，按原日历日期恢复。");
        int count = io.github.link571.timetable.util.ScheduleRules.weekendCount(draft.courses);
        if (count > 0 && PreferenceUtils.getWeekMode(requireContext()) == PreferenceUtils.WEEK_MODE_NORMAL) {
            weekends.setVisibility(View.VISIBLE);
            weekends.setText(getString(R.string.weekend_option, count));
        }
        if (model.backup != null) {
            summary.setText("将新建以下学期，保留本机已有数据。恢复后请复核系统通知和精确闹钟权限。");
            preferences.setVisibility(model.backup.leadMinutes > 0 ? View.VISIBLE : View.GONE);
            list.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, model.backup.details));
            keep.setVisibility(model.backup.warnings > 0 ? View.VISIBLE : View.GONE);
            updateConfirm();
            return;
        }
        date.setVisibility(View.VISIBLE);
        date.setText(getString(R.string.archive_date, DateUtils.civilDate(draft.term.getStartDate())));
        periods.setVisibility(View.VISIBLE);
        periods.setText(getString(R.string.archive_periods, model.times.length));
        expand.setVisibility(review.requiredWeeks > weeks ? View.VISIBLE : View.GONE);
        expand.setText(getString(R.string.archive_expand, review.requiredWeeks));
        boolean warn = !review.issues.isEmpty();
        explanation.setText(warn ? getString(R.string.archive_issues, review.issues.size())
                : getString(R.string.archive_ready));
        keep.setChecked(false);
        keep.setVisibility(warn ? View.VISIBLE : View.GONE);
        list.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, review.issues));
        updateConfirm();
    }

    private void editWeeks(ArchiveReview.Issue row) {
        int count = model.draft.term.getTotalWeeks();
        String[] labels = new String[count];
        boolean[] checked = new boolean[count];
        for (int i = 0; i < count; i++) {
            labels[i] = "第 " + (i+1) + " 周";
            checked[i] = row.course.getWeekPattern().contains(i+1);
        }
        AlertDialog picker = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(row.course.getName() + " · 用所选周次替换原周次")
                .setMultiChoiceItems(labels, checked, (d,i,value) -> checked[i] = value)
                .setNegativeButton("取消", null).setPositiveButton("替换", null).show();
        picker.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            List<Integer> weeks = new ArrayList<>();
            for (int i = 0; i < count; i++) if (checked[i]) weeks.add(i+1);
            if (weeks.isEmpty()) {
                Toast.makeText(requireContext(), "请至少选择一周", Toast.LENGTH_SHORT).show();
                return;
            }
            row.course.setWeekPattern(weeks);
            picker.dismiss();
            refresh();
        });
    }
}

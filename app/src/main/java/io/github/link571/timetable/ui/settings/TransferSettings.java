package io.github.link571.timetable.ui.settings;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.net.Uri;
import android.view.View;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

import io.github.link571.timetable.databinding.SettingsScreenBinding;
import io.github.link571.timetable.R;
import io.github.link571.timetable.util.DateUtils;


final class TransferSettings {
    private final Fragment host;
    private final androidx.activity.result.ActivityResultLauncher<String> exportFile;
    private final androidx.activity.result.ActivityResultLauncher<String> exportAll;
    private final androidx.activity.result.ActivityResultLauncher<String[]> importFile;

    private final androidx.activity.result.ActivityResultLauncher<String> exportWithPrefs;
    private final androidx.activity.result.ActivityResultLauncher<String[]> restoreAll;
    TransferSettings(Fragment host) {
        this.host = host;
        exportFile =
            host.registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
                    uri -> { if (uri != null) transfer(1, uri); });
        exportAll = backupExport(3);
        exportWithPrefs = backupExport(4);
        restoreAll =
            host.registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                    uri -> { if (uri != null) ArchiveDialog.backup(uri).show(host.getChildFragmentManager(), "backup_preview"); });
        importFile =
            host.registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                    uri -> { if (uri != null) transfer(2, uri); });
    }


    void bind(SettingsScreenBinding binding, SettingsViewModel viewModel) {
        binding.panelTransfer.transferActions.setClipToOutline(true);
        binding.panelTransfer.scanImport.setOnClickListener(v -> io.github.link571.timetable.recognition.ScanActivity.open(host.requireContext()));
        binding.panelTransfer.actionCopy.setOnClickListener(v -> transfer(0, null));
        binding.panelTransfer.actionBackup.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(host.requireContext()).setTitle("全部学期备份")
                        .setItems(new String[]{"导出全部学期、作息与特殊日期", "同时导出提醒提前量和课表显示偏好", "从备份恢复全部学期"},
                                (d, choice) -> {
                                    if (choice == 2) restoreAll.launch(new String[]{"application/json","text/plain"});
                                    else (choice == 0 ? exportAll : exportWithPrefs).launch("timetable-backup.json");
                                }).show());
        binding.panelTransfer.actionExport.setOnClickListener(v -> exportFile.launch("timetable.json"));
        binding.panelTransfer.actionImport.setOnClickListener(v ->
                importFile.launch(new String[]{"application/json", "text/plain"}));
        viewModel.getActiveSemester().observe(host.getViewLifecycleOwner(), semester -> {
            var panel = binding.panelTransfer;
            panel.term.setText(semester == null ? host.getString(R.string.transfer_empty) : semester.getName());
            panel.termInfo.setVisibility(semester == null ? View.GONE : View.VISIBLE);
            if (semester != null) {
                panel.termInfo.setText(host.getString(R.string.semester_info,
                        DateUtils.formatMondayDate(semester.getStartDate()), semester.getTotalWeeks()));
            }
            for (View action : new View[]{panel.actionCopy, panel.actionExport}) {
                action.setEnabled(semester != null);
                action.setAlpha(semester == null ? .45f : 1f);
            }
        });
    }

    private androidx.activity.result.ActivityResultLauncher<String> backupExport(int mode) {
        return host.registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
                uri -> { if (uri != null) transfer(mode, uri); });
    }

    private void transfer(int mode, Uri uri) {
        if (mode == 2) {
            ArchiveDialog.open(uri).show(host.getChildFragmentManager(), "archive_preview");
            return;
        }
        android.content.Context context = host.requireContext().getApplicationContext();
        io.github.link571.timetable.data.AppExecutors.getInstance().diskIO().execute(() -> {
            io.github.link571.timetable.repository.SemesterArchive archive = new io.github.link571.timetable.repository.SemesterArchive(context);
            String message;
            try {
                if (mode == 0) archive.copy();
                else if (mode == 1) archive.exportTo(uri);
                else new io.github.link571.timetable.repository.FullBackup(context).exportTo(uri, mode == 4);
                message = mode != 0 ? "课表已导出" : "已创建并切换至新学期，请核对开学日期";
            } catch (IllegalArgumentException limit) {
                message = limit.getMessage();
            } catch (Exception error) {
                message = error instanceof IllegalStateException ? "请先创建学期" : "操作失败，请检查文件格式或读写权限";
            }
            String result = message;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                    Toast.makeText(context, result, Toast.LENGTH_LONG).show());
        });
    }
}

package io.github.link571.timetable.ui.settings;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

import io.github.link571.timetable.BuildConfig;
import io.github.link571.timetable.databinding.SettingsScreenBinding;
import io.github.link571.timetable.R;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

final class AboutSettings {
    private final Fragment host;
    private SettingsScreenBinding binding;

    AboutSettings(Fragment host) {
        this.host = host;
    }

    void unbind() { binding = null; }

    void bind(SettingsScreenBinding binding, SettingsViewModel viewModel) {
        this.binding = binding;
        // 动态设置版本号
        binding.tvAppVersion.setText(host.getString(R.string.app_version, BuildConfig.VERSION_NAME));
        binding.githubAddress.setText(GitHubRelease.REPOSITORY.substring("https://".length()));
        binding.githubRepo.setOnClickListener(v -> openLink(GitHubRelease.REPOSITORY));
        binding.openLicense.setOnClickListener(v -> showLicense());
        binding.checkUpdates.setOnClickListener(v -> viewModel.checkUpdates());
        viewModel.getUpdate().observe(host.getViewLifecycleOwner(), this::showUpdate);

    }

    private void openLink(String url) {
        try {
            host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            Toast.makeText(host.requireContext(), R.string.no_browser, Toast.LENGTH_SHORT).show();
        }
    }

    private void showLicense() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                host.requireContext().getAssets().open("LICENSE"), StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                text.append(line).append('\n');
            }
            new MaterialAlertDialogBuilder(host.requireContext())
                    .setTitle(R.string.open_source_license)
                    .setMessage(text.toString().trim())
                    .setPositiveButton(R.string.license_close, null)
                    .show();
        } catch (IOException e) {
            Toast.makeText(host.requireContext(), R.string.license_unavailable, Toast.LENGTH_SHORT).show();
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
                binding.updateStatus.setText(host.getString(R.string.update_available, release.tag));
                break;
            case CURRENT: binding.updateStatus.setText(R.string.latest_installed); break;
            case MISSING: binding.updateStatus.setText(R.string.release_missing); break;
            case LIMIT: binding.updateStatus.setText(R.string.release_limit); break;
            case UNKNOWN_TAG: binding.updateStatus.setText(R.string.release_unknown); break;
            case FAILED: binding.updateStatus.setText(R.string.release_failed); break;
            case CHECKING: break;
        }
    }
}

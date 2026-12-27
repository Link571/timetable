package io.github.link571.timetable.ui.settings;

import android.app.Dialog;
import android.os.Bundle;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;

abstract class SemesterDialog extends DialogFragment {
    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle state) {
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        return dialog;
    }

    @Override public void onStart() {
        super.onStart();
        int width = Math.min(480, getResources().getConfiguration().screenWidthDp - 24);
        requireDialog().getWindow().setLayout(Math.round(width * getResources().getDisplayMetrics().density),
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}

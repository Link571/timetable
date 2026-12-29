package io.github.link571.timetable.ui.settings;

import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.RadioGroup;
import io.github.link571.timetable.MainActivity;
import io.github.link571.timetable.ui.widget.TimetableWidgetProvider;

import androidx.fragment.app.Fragment;

import io.github.link571.timetable.databinding.SettingsScreenBinding;
import io.github.link571.timetable.R;
import io.github.link571.timetable.util.ColorUtils;
import io.github.link571.timetable.util.PreferenceUtils;


final class ThemeSettings {
    private final Fragment host;
    private SettingsScreenBinding binding;
    private final androidx.activity.result.ActivityResultLauncher<String> backgroundPicker;

    ThemeSettings(Fragment host) {
        this.host = host;
        backgroundPicker =
            host.registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(),
                    uri -> {
                        if (uri != null) GridStyle.saveImage(host.requireContext(), uri);
                    });

    }

    void unbind() { binding = null; }

    void bind(SettingsScreenBinding binding) {
        this.binding = binding;
        binding.menuAppearance.setOnClickListener(v -> GridStyle.show(host.requireContext(), () -> backgroundPicker.launch("image/*")));
        setupThemeColorPicker();
    }

    private void bindOptions(RadioGroup group, String key) {
        int option = PreferenceUtils.appearance(host.requireContext(), key);
        group.check(group.getChildAt(option).getId());
        group.setOnCheckedChangeListener((buttons, id) -> {
            int index = buttons.indexOfChild(buttons.findViewById(id));
            if (index < 0 || index == PreferenceUtils.appearance(host.requireContext(), key)) return;
            PreferenceUtils.setAppearance(host.requireContext(), key, index);
            if (PreferenceUtils.MODE.equals(key)) TimetableWidgetProvider.refreshAll(host.requireContext());
            ((MainActivity) host.requireActivity()).applyAppearance();
        });
    }

    private void setupThemeColorPicker() {
        bindOptions(binding.themeMode, PreferenceUtils.MODE);
        bindOptions(binding.themeBar, PreferenceUtils.BAR);
        bindOptions(binding.themeGlass, PreferenceUtils.GLASS);
        int selected = PreferenceUtils.getThemeColor(host.requireContext());
        float density = host.getResources().getDisplayMetrics().density;
        String[] names = host.getResources().getStringArray(R.array.theme_colors);
        LinearLayout row = null;
        int columns = 6;
        for (int i = 0; i <= ColorUtils.PREDEFINED_COLORS.length; i++) {
            if (i % columns == 0) {
                row = new LinearLayout(host.requireContext());
                row.setWeightSum(columns);
                binding.themeColorPicker.addView(row, LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
            }
            int color = i == 0 ? 0xFF1565C0 : ColorUtils.PREDEFINED_COLORS[i - 1];
            TextView swatch = new TextView(host.requireContext());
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
                PreferenceUtils.setThemeColor(host.requireContext(), color);
                for (int r = 0; r < binding.themeColorPicker.getChildCount(); r++) {
                    LinearLayout line = (LinearLayout) binding.themeColorPicker.getChildAt(r);
                    for (int c = 0; c < line.getChildCount(); c++) {
                        TextView item = (TextView) line.getChildAt(c);
                        item.setSelected(item == v);
                        item.setText(item == v ? "✓" : "");
                    }
                }
                ((MainActivity) host.requireActivity()).applyAppearance();
            });
            row.addView(swatch, new LinearLayout.LayoutParams(0, Math.round(48 * density), 1));
        }
    }
}

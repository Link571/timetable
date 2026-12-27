package io.github.link571.timetable;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import io.github.link571.timetable.util.PreferenceUtils;


import io.github.link571.timetable.databinding.ActivityMainBinding;
import io.github.link571.timetable.util.NotificationHelper;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;
import io.github.link571.timetable.ui.course.CourseManagementFragment;
import io.github.link571.timetable.ui.settings.SettingsFragment;
import io.github.link571.timetable.ui.timetable.TimetableFragment;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;

    @Override protected void attachBaseContext(android.content.Context base) {
        int percent = PreferenceUtils.fontPercent(base);
        if (percent != 100) {
            android.content.res.Configuration config = new android.content.res.Configuration();
            config.fontScale = base.getResources().getConfiguration().fontScale * percent / 100f;
            base = base.createConfigurationContext(config);
        }
        super.attachBaseContext(base);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        getDelegate().setLocalNightMode(nightMode());
        setTheme(R.style.Theme_Timetable);
        int[] fonts = {0, R.style.AppFont1, R.style.AppFont2, R.style.AppFont3};
        int font = fonts[PreferenceUtils.fontIndex(this)];
        if (font != 0) getTheme().applyStyle(font, true);
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        if (savedInstanceState == null && android.content.Intent.ACTION_MAIN.equals(getIntent().getAction())) {
            showCampusIntro();
        }

        NotificationHelper.createNotificationChannel(this);
        io.github.link571.timetable.repository.TimetableRepository.getInstance(this).refreshSchedule();

        getOnBackPressedDispatcher().addCallback(this, tabBack);
        binding.navView.setOnItemSelectedListener(item -> showTab(item.getItemId()));
        binding.navView.setSelectedItemId(savedInstanceState == null ? R.id.navigation_home
                : savedInstanceState.getInt("selectedTab", R.id.navigation_home));
        ViewCompat.setOnApplyWindowInsetsListener(binding.barHost, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, 0, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        applyAppearance();
    }

    private final OnBackPressedCallback tabBack = new OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() {
            // Route Back once, independent of lifecycle callback order after recreation.
            Fragment active = getSupportFragmentManager().getPrimaryNavigationFragment();
            if (active instanceof SettingsFragment && ((SettingsFragment) active).closeDetail()) return;
            binding.navView.setSelectedItemId(R.id.navigation_home);
        }
    };

    // Keep at most the three visited tabs. FragmentManager restores them after recreation.
    private boolean showTab(int id) {
        FragmentManager manager = getSupportFragmentManager();
        if (manager.isStateSaved()) return false;
        Fragment current = manager.getPrimaryNavigationFragment();
        String tag = "tab:" + id;
        Fragment next = manager.findFragmentByTag(tag);
        tabBack.setEnabled(id != R.id.navigation_home);
        if (next != null && next == current) return true;
        FragmentTransaction tx = manager.beginTransaction().setReorderingAllowed(true);
        if (current != null) {
            View focus = getCurrentFocus();
            if (focus instanceof android.widget.EditText) {
                getSystemService(android.view.inputmethod.InputMethodManager.class)
                        .hideSoftInputFromWindow(focus.getWindowToken(), 0);
                focus.clearFocus();
            }
            tx.hide(current).setMaxLifecycle(current, Lifecycle.State.STARTED);
        }
        if (next == null) {
            if (id == R.id.navigation_dashboard) next = new CourseManagementFragment();
            else if (id == R.id.navigation_notifications) next = new SettingsFragment();
            else next = new TimetableFragment();
            tx.add(R.id.tab_container, next, tag);
        } else {
            tx.show(next);
        }
        tx.setMaxLifecycle(next, Lifecycle.State.RESUMED)
                .setPrimaryNavigationFragment(next).commitNow();
        return true;
    }

    @Override protected void onSaveInstanceState(@androidx.annotation.NonNull Bundle state) {
        state.putInt("selectedTab", binding.navView.getSelectedItemId());
        super.onSaveInstanceState(state);
    }

    private int nightMode() {
        switch (PreferenceUtils.appearance(this, PreferenceUtils.MODE)) {
            case 1: return AppCompatDelegate.MODE_NIGHT_YES;
            case 2: return AppCompatDelegate.MODE_NIGHT_NO;
            default: return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        }
    }

    public void applyAppearance() {
        boolean floating = PreferenceUtils.appearance(this, PreferenceUtils.BAR) == 1;
        int glass = PreferenceUtils.appearance(this, PreferenceUtils.GLASS);
        binding.glassContent.setGlass(binding.navView, floating, glass);
        binding.navView.configure(floating, glass, PreferenceUtils.getThemeColor(this));
        getDelegate().setLocalNightMode(nightMode());
    }

    private void showCampusIntro() {
        if (android.provider.Settings.Global.getFloat(getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return;
        ViewGroup root = binding.getRoot();
        View intro = getLayoutInflater().inflate(R.layout.campus_intro, root, false);
        intro.setElevation(32 * getResources().getDisplayMetrics().density);
        root.addView(intro);
        intro.setOnClickListener(v -> {
            v.animate().cancel();
            root.removeView(v);
        });
        intro.animate().alpha(0f).setStartDelay(700L).setDuration(220L)
                .withEndAction(() -> root.removeView(intro)).start();
    }
}

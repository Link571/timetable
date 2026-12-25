package com.example.timetable;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;


import com.example.timetable.databinding.ActivityMainBinding;
import com.example.timetable.util.NotificationHelper;
import androidx.appcompat.app.AppCompatActivity;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.navigation.ui.NavigationUI;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(R.style.Theme_Timetable);
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        if (savedInstanceState == null && android.content.Intent.ACTION_MAIN.equals(getIntent().getAction())) {
            showCampusIntro();
        }

        NotificationHelper.createNotificationChannel(this);
        com.example.timetable.repository.TimetableRepository.getInstance(this).refreshSchedule();

        NavController navController = Navigation.findNavController(this, R.id.nav_host_fragment_activity_main);
        NavigationUI.setupWithNavController(binding.navView, navController);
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

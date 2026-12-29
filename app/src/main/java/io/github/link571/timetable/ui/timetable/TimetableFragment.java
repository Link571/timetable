package io.github.link571.timetable.ui.timetable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.ui.settings.AddSemesterDialog;
import io.github.link571.timetable.databinding.FragmentTimetableBinding;
import io.github.link571.timetable.R;
import io.github.link571.timetable.ui.course.CourseEditDialogFragment;
import io.github.link571.timetable.ui.course.CourseSlotDialogFragment;
import io.github.link571.timetable.ui.widget.WeekSwipeLayout;
import io.github.link571.timetable.util.PreferenceUtils;

public class TimetableFragment extends Fragment {

    private FragmentTimetableBinding binding;
    private TimetableViewModel viewModel;
    private View barHost;
    private final View.OnLayoutChangeListener barLayout = (v, l, t, r, b, ol, ot, or, ob) ->
            updateBarClearance(b - t);

    private void updateBarClearance(int barHeight) {
        Configuration config = getResources().getConfiguration();
        boolean landscapeTablet = config.orientation == Configuration.ORIENTATION_LANDSCAPE
                && (config.smallestScreenWidthDp >= 600 || config.screenWidthDp >= 840);
        // The host includes the system inset and both margins of the floating bar.
        // Keep the tablet viewport above it, while phones still scroll under the glass.
        View scroll = binding.periodScroll;
        int margin = landscapeTablet ? barHeight : 0;
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) scroll.getLayoutParams();
        if (params.bottomMargin != margin) {
            params.bottomMargin = margin;
            scroll.setLayoutParams(params);
        }
        int gap = Math.round(10 * getResources().getDisplayMetrics().density);
        scroll.setPadding(0, 0, 0, barHeight - margin + gap);
    }

    // 滑动切换周次的动画状态
    private boolean isWeekAnimating = false;
    private int pendingWeekDir = 0; // 1=下一周, -1=上一周
    private int weekAnimationGeneration = 0;
    // 防卡死：动画超时后强制重置
    private final Runnable animationTimeoutRunnable = this::resetWeekTransitionState;
    // 平滑滑动切周：手指拖动时内容实时跟随
    private boolean touchAtBoundary = false; // 是否处于边界阻力状态
    private static final int SWIPE_MIN_DISTANCE_DP = 60;  // 最小滑动距离（dp）
    private static final float BOUNDARY_RESISTANCE = 0.25f; // 边界阻力系数

    // SharedPreferences 监听器：设置页修改节次/显示模式后，课表页自动刷新
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
        (sharedPrefs, key) -> {
            if (key == null || binding == null || viewModel == null) return;
            switch (key) {
                case "morning_count":
                case "afternoon_count":
                case "evening_count":
                case "period_times":
                case PreferenceUtils.OFF_WEEK:
                    // 节次数或节次时间变更 → 重建课表网格
                    viewModel.refreshGrid();
                    break;
                case "week_mode":
                    // 显示模式（5天/7天）变更 → 重新计算单元格尺寸
                    render();
                    break;
            }
        };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentTimetableBinding.inflate(inflater, container, false);


        // 适配系统状态栏：给根布局添加顶部内边距，避免内容被状态栏遮挡
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int statusBarHeight = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            v.setPadding(0, statusBarHeight, 0, 0);
            return insets;
        });
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        barHost = requireActivity().findViewById(R.id.bar_host);
        barHost.addOnLayoutChangeListener(barLayout);
        updateBarClearance(barHost.getHeight());
        viewModel = new ViewModelProvider(this).get(TimetableViewModel.class);


        binding.prev.setOnClickListener(v -> viewModel.prevWeek());
        binding.next.setOnClickListener(v -> viewModel.nextWeek());
        binding.today.setOnClickListener(v -> viewModel.showToday());
        binding.tvWeekInfo.setOnClickListener(v -> {
            int total = viewModel.getTotalWeeks();
            if (total < 1) return;
            String[] weeks = new String[total];
            for (int i = 0; i < total; i++) weeks[i] = "第 " + (i + 1) + " 周";
            new MaterialAlertDialogBuilder(requireContext()).setTitle("跳转周次")
                    .setSingleChoiceItems(weeks, viewModel.getCurrentWeek().getValue() - 1, (dialog, index) -> {
                        viewModel.selectWeek(index + 1);
                        dialog.dismiss();
                    }).show();
        });
        binding.gridImport.setOnClickListener(v -> io.github.link571.timetable.recognition.ScanActivity.open(requireContext()));
        binding.tvEmpty.setOnClickListener(v -> createSemester());
        binding.weekViewport.addOnLayoutChangeListener((v,l,top,r,b,ol,ot,or,ob) -> {
            if (r - l != or - ol) render();
        });
        viewModel.getGridData().observe(getViewLifecycleOwner(), items -> {
            render();

            // 新周次内容从手指滑动的对侧平移滑入（保持不透明，避免露出底色）
            if (isWeekAnimating && pendingWeekDir != 0) {
                View timetableArea = binding.timetableContainer;
                if (timetableArea != null) {
                    timetableArea.removeCallbacks(animationTimeoutRunnable);
                    final int animationGeneration = weekAnimationGeneration;

                    int screenWidth = timetableArea.getWidth();
                    // 新内容从滑动方向的对侧开始，全程不透明
                    timetableArea.setTranslationX(pendingWeekDir > 0 ? screenWidth : -screenWidth);
                    timetableArea.setAlpha(1f);

                    timetableArea.animate()
                        .translationX(0f)
                        .setDuration(280)
                        .setInterpolator(new DecelerateInterpolator(2.0f))
                        .withEndAction(() -> {
                            if (animationGeneration == weekAnimationGeneration) {
                                isWeekAnimating = false;
                                pendingWeekDir = 0;
                                timetableArea.removeCallbacks(animationTimeoutRunnable);
                                timetableArea.setTranslationX(0f);
                                timetableArea.setAlpha(1f);
                            }
                        })
                        .start();
                    timetableArea.postDelayed(animationTimeoutRunnable, 1500);
                } else {
                    isWeekAnimating = false;
                    pendingWeekDir = 0;
                }
            }
        });

        // 当前周次文字
        viewModel.getWeekInfo().observe(getViewLifecycleOwner(), weekText -> {
            if (weekText != null && !weekText.isEmpty()) {
                binding.tvWeekInfo.setText(weekText);
                binding.tvWeekInfo.setVisibility(View.VISIBLE);
            } else {
                binding.tvWeekInfo.setVisibility(View.GONE);
            }
        });

        // 表头日期


        // 左右滑动切换周次 —— 手指拖动时内容实时跟随，松手后平滑完成或弹回
        int swipeMinPx = (int) TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, SWIPE_MIN_DISTANCE_DP, getResources().getDisplayMetrics());

        binding.weekViewport.setOnSwipeListener(new WeekSwipeLayout.OnSwipeListener() {
            @Override
            public void onSwipeStart() {
                // 新手势可以安全打断尚未结束的切周动画，避免页面停在屏幕边缘。
                resetWeekTransitionState();
            }

            @Override
            public void onSwipeMove(float rawDx, float rawDy) {
                float dx = rawDx;
                Integer week = viewModel.getCurrentWeek().getValue();
                if (week != null) {
                    int totalWeeks = viewModel.getTotalWeeks();
                    if ((dx > 0 && week <= 1) || (dx < 0 && week >= totalWeeks)) {
                        dx *= BOUNDARY_RESISTANCE;
                        touchAtBoundary = true;
                    } else {
                        touchAtBoundary = false;
                    }
                }

                binding.timetableContainer.setTranslationX(dx);
            }

            @Override
            public void onSwipeEnd(float totalDx, float totalDy, boolean cancelled) {
                if (!cancelled && Math.abs(totalDx) > swipeMinPx
                        && Math.abs(totalDx) > Math.abs(totalDy) && !touchAtBoundary) {
                    commitSwipeTransition(totalDx > 0 ? -1 : 1);
                } else {
                    snapBackToCenter();
                }
                touchAtBoundary = false;
            }
        });

        // FAB 添加课程（不预设星期和节次）
        binding.gridAddCourse.setOnClickListener(v -> {
            if (viewModel.semester() == null) createSemester();
            else edit(null, 0, 0);
        });

        // 注册 SharedPreferences 监听器，实现设置变更后自动刷新课表
        requireContext().getSharedPreferences("timetable_prefs", android.content.Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(prefsListener);
    }

    /**
     * 松手后无缝切换周次：立刻重置位置 → 切换数据 → 新内容从对侧滑入
     * 无中间滑出阶段，避免露出背景色
     * @param direction 1=下一周, -1=上一周
     */
    private void commitSwipeTransition(int direction) {
        if (isWeekAnimating) {
            resetWeekTransitionState();
        }

        Integer week = viewModel.getCurrentWeek().getValue();
        if (week == null) {
            snapBackToCenter();
            return;
        }

        // 双向边界检查
        if (direction < 0 && week <= 1) {
            snapBackToCenter();
            return;
        }
        if (direction > 0 && week >= viewModel.getTotalWeeks()) {
            snapBackToCenter();
            return;
        }

        View timetableArea = binding.timetableContainer;
        if (timetableArea == null) {
            if (direction > 0) viewModel.nextWeek();
            else viewModel.prevWeek();
            return;
        }

        // 取消触摸拖拽的残留位移，立刻归位
        timetableArea.animate().cancel();
        timetableArea.setTranslationX(0f);
        timetableArea.setAlpha(1f);

        // 标记动画状态，观察者收到新数据后执行滑入动画
        weekAnimationGeneration++;
        isWeekAnimating = true;
        pendingWeekDir = direction;

        // 直接切换周次数据（LiveData 同步分发 → 观察者立即设新内容到对侧并滑入）
        if (direction > 0) viewModel.nextWeek();
        else viewModel.prevWeek();
    }

    /** 取消当前动画并同步清理状态与视图位移。 */
    private void resetWeekTransitionState() {
        weekAnimationGeneration++;
        isWeekAnimating = false;
        pendingWeekDir = 0;
        touchAtBoundary = false;

        if (binding == null) return;
        View timetableArea = binding.timetableContainer;
        timetableArea.removeCallbacks(animationTimeoutRunnable);
        timetableArea.animate().withEndAction(null).cancel();
        timetableArea.setTranslationX(0f);
        timetableArea.setAlpha(1f);
        timetableArea.setScaleX(1f);
        timetableArea.setScaleY(1f);
    }

    /**
     * 松手时滑动距离不足阈值或处于边界 → 平滑弹回原位
     */
    private void snapBackToCenter() {
        View timetableArea = binding.timetableContainer;
        if (timetableArea == null) return;

        timetableArea.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(200)
            .setInterpolator(new DecelerateInterpolator(1.5f))
            .start();
    }

    private void createSemester() {
        AddSemesterDialog.show(this);
    }

    private void edit(Course course, int day, int period) {
        CourseEditDialogFragment.newInstance(course, day, period).show(getParentFragmentManager(), "CourseEditDialog");
    }

    private TimetableAdapter adapter;

    private boolean pendingRender;
    private long renderedMinute;
    private java.util.Map<String, ?> lastStyle;
    private int lastAccent;

    private void render() {
        if (binding == null || viewModel == null) return;
        pendingRender = isHidden();
        if (pendingRender) return;
        renderedMinute = System.currentTimeMillis() / 60000;
        io.github.link571.timetable.data.model.Semester semester = viewModel.semester();
        boolean ready = semester != null;
        binding.weekViewport.setVisibility(ready ? View.VISIBLE : View.GONE);
        binding.emptyActions.setVisibility(ready ? View.GONE : View.VISIBLE);
        binding.tvEmpty.setVisibility(ready ? View.GONE : View.VISIBLE);
        binding.tvEmpty.setText("＋  创建第一个学期");
        binding.semesterLabel.setText(ready ? semester.getName() + "  ·  共 " + semester.getTotalWeeks() + " 周" : "欢迎使用课程表");
        String summary = viewModel.summary();
        int line = summary.indexOf('\n');
        android.text.SpannableString caption = new android.text.SpannableString(summary);
        if (line > 0) {
            caption.setSpan(new android.text.style.RelativeSizeSpan(.84f), 0, line, 0);
            caption.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), line + 1, summary.length(), 0);
        }
        binding.summary.setText(caption);
        binding.prev.setVisibility(ready ? View.VISIBLE : View.GONE);
        binding.next.setVisibility(ready ? View.VISIBLE : View.GONE);
        binding.today.setVisibility(ready ? View.VISIBLE : View.GONE);
        binding.weekendToggle.setVisibility(View.GONE);
        if (!ready) return;
        int week = viewModel.getCurrentWeek().getValue();
        binding.prev.setAlpha(week == 1 ? .3f : 1f);
        binding.next.setAlpha(week == semester.getTotalWeeks() ? .3f : 1f);
        int mode = PreferenceUtils.getWeekMode(requireContext());
        int count = viewModel.weekendCount();
        int days = PreferenceUtils.displayedDays(mode, count);
        if (days == 5 && count > 0) {
            binding.weekendToggle.setVisibility(View.VISIBLE);
            binding.weekendToggle.setText(getString(R.string.weekend_hidden, count));
        }
        if (adapter == null) adapter = new TimetableAdapter(requireContext(), this::openSlot);
        adapter.render(binding, viewModel.getGridData().getValue(), viewModel.getHeaderDates().getValue(), viewModel.today(), days, week);
    }

    private void openSlot(int day, int period, io.github.link571.timetable.data.model.Course course) {
        int week = viewModel.getCurrentWeek().getValue();
        String special = viewModel.special(week, day == 0 ? course.getDayOfWeek() : day);
        if (!special.isEmpty()) {
            String message = special.equals("停课") ? "当天已停课" : "当天按指定日期的原课表上课";
            if (course != null) message += "\n" + course.getName() + " · " + course.getClassroom();
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setTitle(special).setMessage(message + "\n可在设置 → 特殊日期安排中调整。")
                    .setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        if (day == 0 || course == null) edit(course, day, period);
        else CourseSlotDialogFragment.newInstance(day, period, week).show(getParentFragmentManager(), "CourseSlotDialog");
    }

    private long lastDate;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (binding == null) return;
            long date = io.github.link571.timetable.util.DateUtils.getTodayStart();
            if (lastDate != date && viewModel.semester() != null) viewModel.showToday();
            else render();
            lastDate = date;
            binding.getRoot().postDelayed(this, 60000 - System.currentTimeMillis() % 60000);
        }
    };

    @Override public void onResume() {
        super.onResume();
        io.github.link571.timetable.ui.settings.GridStyle.applyBackground(binding.wallpaper);
        long date = io.github.link571.timetable.util.DateUtils.getTodayStart();
        if (lastDate != 0 && lastDate != date && viewModel.semester() != null) viewModel.showToday();
        java.util.Map<String, ?> style = requireContext().getSharedPreferences("grid_style", 0).getAll();
        int accent = PreferenceUtils.getThemeColor(requireContext());
        if (lastStyle != null && (!style.equals(lastStyle) || accent != lastAccent)) {
            adapter = null;
            pendingRender = true;
        }
        lastStyle = style;
        lastAccent = accent;
        if (pendingRender || renderedMinute != System.currentTimeMillis() / 60000) render();
        lastDate = date;
        binding.getRoot().postDelayed(tick, 60000 - System.currentTimeMillis() % 60000);
    }

    @Override public void onPause() {
        binding.getRoot().removeCallbacks(tick);
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        barHost.removeOnLayoutChangeListener(barLayout);
        barHost = null;
        resetWeekTransitionState();
        // 注销 SharedPreferences 监听器，防止内存泄漏
        if (getContext() != null) {
            getContext().getSharedPreferences("timetable_prefs", android.content.Context.MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(prefsListener);
        }
        adapter = null;
        binding = null;
        super.onDestroyView();
    }
}

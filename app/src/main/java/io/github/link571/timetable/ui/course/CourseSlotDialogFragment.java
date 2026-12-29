package io.github.link571.timetable.ui.course;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.link571.timetable.R;
import io.github.link571.timetable.data.AppExecutors;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.databinding.DialogCourseSlotBinding;
import io.github.link571.timetable.databinding.ItemSlotCourseBinding;
import io.github.link571.timetable.repository.TimetableRepository;
import io.github.link571.timetable.util.WeekPatternUtils;
import io.github.link571.timetable.util.PreferenceUtils;
import io.github.link571.timetable.util.ScheduleRules;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * 课表时段二级页面：点击课表单元格后弹出，展示该时段所有课程
 */
public class CourseSlotDialogFragment extends BottomSheetDialogFragment {

    private static final String ARG_DAY = "day";
    private static final String ARG_PERIOD = "period";

    private DialogCourseSlotBinding binding;
    private TimetableRepository repository;
    private final ExecutorService executor = AppExecutors.getInstance().diskIO();
    private int dayOfWeek;
    private int period;

    public static CourseSlotDialogFragment newInstance(int dayOfWeek, int period, int week) {
        CourseSlotDialogFragment fragment = new CourseSlotDialogFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_DAY, dayOfWeek);
        args.putInt(ARG_PERIOD, period);
        args.putInt("week", week);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        repository = TimetableRepository.getInstance(requireContext());
        if (getArguments() != null) {
            dayOfWeek = getArguments().getInt(ARG_DAY, 1);
            period = getArguments().getInt(ARG_PERIOD, 1);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(d -> {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                BottomSheetBehavior.from(bottomSheet).setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = DialogCourseSlotBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        String[] dayNames = {"", "周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        binding.tvSlotTitle.setText(dayNames[dayOfWeek] + " 第" + period + "节");

        int week = requireArguments().getInt("week");
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        boolean showOffWeek = PreferenceUtils.showOffWeek(requireContext());
        int limit = PreferenceUtils.getTotalPeriodCount(requireContext());
        executor.execute(() -> {
            Semester semester = repository.getActiveSemesterSync();
            if (semester == null) {
                main.post(() -> { if (binding != null && binding.getRoot() == view) dismissAllowingStateLoss(); });
                return;
            }
            List<Course> dayCourses = repository.getCoursesBySemesterAndDaySync(
                semester.getId(), dayOfWeek);
            List<Course> matched = new ArrayList<>();
            for (Course c : dayCourses) {
                int endPeriod = c.getStartPeriod() + c.getDuration();
                if (period >= c.getStartPeriod() && period < endPeriod
                        && ScheduleRules.visible(c, week, semester.getTotalWeeks(), limit, showOffWeek)) {
                    WeekPatternUtils.addToSlot(matched, c, week, showOffWeek);
                }
            }

            main.post(() -> {
                if (binding == null || binding.getRoot() != view || !isAdded()) return;
                String timeStr = WeekPatternUtils.getPeriodTime(requireContext(), period);
                if (timeStr != null && !timeStr.isEmpty()) {
                    binding.tvSlotTime.setText(timeStr);
                } else {
                    binding.tvSlotTime.setVisibility(View.GONE);
                }

                int totalWeeks = semester.getTotalWeeks();
                binding.containerCourses.removeAllViews();
                if (matched.isEmpty()) {
                    binding.tvSlotEmpty.setVisibility(View.VISIBLE);
                } else {
                    binding.tvSlotEmpty.setVisibility(View.GONE);
                    for (Course course : matched) {
                        addCourseItem(course, totalWeeks);
                    }
                }
            });
        });

        binding.btnSlotAdd.setOnClickListener(v -> {
            androidx.fragment.app.FragmentManager fm = getParentFragmentManager();
            dismiss();
            CourseEditDialogFragment dialog = CourseEditDialogFragment.newInstance(null, dayOfWeek, period);
            dialog.show(fm, "CourseEditDialog");
        });
    }

    private void addCourseItem(Course course, int totalWeeks) {
        ItemSlotCourseBinding itemBinding = ItemSlotCourseBinding.inflate(
            LayoutInflater.from(requireContext()), binding.containerCourses, false);

        itemBinding.vColorBar.setBackgroundColor(course.getColor());
        boolean active = WeekPatternUtils.isActiveInWeek(course.getWeekPattern(), requireArguments().getInt("week"));
        itemBinding.tvCourseName.setText(active ? course.getName() : getString(R.string.off_week_course, course.getName()));
        itemBinding.changeOnce.setVisibility(active ? View.VISIBLE : View.GONE);

        StringBuilder info = new StringBuilder();
        if (course.getTeacher() != null && !course.getTeacher().isEmpty()) {
            info.append(course.getTeacher());
        }
        if (course.getClassroom() != null && !course.getClassroom().isEmpty()) {
            if (info.length() > 0) info.append(" · ");
            info.append(course.getClassroom());
        }
        int endPeriod = course.getStartPeriod() + course.getDuration() - 1;
        if (endPeriod > course.getStartPeriod()) {
            info.append(" · 第").append(course.getStartPeriod()).append("-").append(endPeriod).append("节");
        }
        itemBinding.tvCourseInfo.setText(info.toString());

        itemBinding.tvCourseWeeks.setText(WeekPatternUtils.formatForDisplay(course.getWeekPattern(), totalWeeks));

        itemBinding.getRoot().setOnClickListener(v -> {
            androidx.fragment.app.FragmentManager fm = getParentFragmentManager();
            dismiss();
            CourseEditDialogFragment dialog = CourseEditDialogFragment.newInstance(course, dayOfWeek, period);
            dialog.show(fm, "CourseEditDialog");
        });

        itemBinding.changeOnce.setOnClickListener(v -> {
            int week = requireArguments().getInt("week");
            new MaterialAlertDialogBuilder(requireContext()).setTitle(course.getName() + " · 第 " + week + " 周")
                    .setItems(new String[]{"仅本周调课", "仅本周停课", "复制课程"}, (dialog, action) -> {
                        if (action == 1) {
                            new MaterialAlertDialogBuilder(requireContext())
                                    .setMessage("确认取消这一次上课和提醒？").setNegativeButton("返回", null)
                                    .setPositiveButton("停课", (d,w) -> {
                                        repository.skipWeek(course.getId(), week);
                                        dismiss();
                                    }).show();
                            return;
                        }
                        CourseEditDialogFragment editor = CourseEditDialogFragment.newInstance(course, dayOfWeek, period);
                        editor.requireArguments().putInt("occurrence", action == 0 ? week : -1);
                        editor.show(getParentFragmentManager(), "CourseEditDialog");
                        dismiss();
                    }).show();
        });
        binding.containerCourses.addView(itemBinding.getRoot());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

package io.github.link571.timetable.ui.course;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.graphics.drawable.GradientDrawable;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.link571.timetable.R;
import io.github.link571.timetable.data.AppExecutors;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.databinding.DialogCourseEditBinding;
import io.github.link571.timetable.repository.TimetableRepository;
import io.github.link571.timetable.util.ColorUtils;
import io.github.link571.timetable.util.PreferenceUtils;
import io.github.link571.timetable.util.ScheduleRules;
import io.github.link571.timetable.ui.settings.AddSemesterDialog;
import io.github.link571.timetable.ui.settings.CourseTimeSettingsDialog;
import io.github.link571.timetable.util.WeekPatternUtils;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;

public class CourseEditDialogFragment extends BottomSheetDialogFragment {

    private static final String ARG_COURSE = "course";
    private static final String ARG_DAY = "day";
    static final String ARG_GROUPED = "groupedSlot";
    private static final String ARG_PERIOD = "period";

    private DialogCourseEditBinding binding;
    private TimetableRepository repository;
    private final ExecutorService executor = AppExecutors.getInstance().diskIO();
    private Course existingCourse;
    private int presetDay;
    private int presetPeriod;
    private final ArrayList<Course> slots = new ArrayList<>();
    private int startPeriod;
    private int duration;
    private int selectedColor;
    private boolean explicitColor;
    private String selectedPatternType = WeekPatternUtils.PRESET_ALL;
    private int occurrence;
    private boolean retainedPeriod, retainedWeeks;
    private List<Integer> initialWeeks;
    private Semester editingSemester;
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());

    public static CourseEditDialogFragment newInstance(@Nullable Course course, int dayOfWeek, int startPeriod) {
        CourseEditDialogFragment fragment = new CourseEditDialogFragment();
        Bundle args = new Bundle();
        args.putSerializable(ARG_COURSE, course);
        args.putInt(ARG_DAY, dayOfWeek);
        args.putInt(ARG_PERIOD, startPeriod);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        repository = TimetableRepository.getInstance(requireContext());
        if (getArguments() != null) {
            existingCourse = (Course) getArguments().getSerializable(ARG_COURSE);
            occurrence = getArguments().getInt("occurrence", 0);
            presetDay = getArguments().getInt(ARG_DAY, 0);
            presetPeriod = getArguments().getInt(ARG_PERIOD, 0);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        // Keep vertical swipes inside the form, including downward swipes from the notes field.
        BottomSheetBehavior<?> sheet = dialog.getBehavior();
        sheet.setMaxWidth(Math.round(640 * getResources().getDisplayMetrics().density));
        sheet.setDraggable(false);
        // Start expanded before layout so only the window's entrance animation runs.
        sheet.setState(BottomSheetBehavior.STATE_EXPANDED);
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = DialogCourseEditBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        binding.closeForm.setOnClickListener(v -> dismiss());
        binding.formTitle.setText(existingCourse == null ? R.string.add_course
                : occurrence == -1 ? R.string.course_copy_title : R.string.course_edit_title);
        setupDaySpinner();
        int day = existingCourse == null ? presetDay : existingCourse.getDayOfWeek();
        if (day > 0) binding.spinnerDay.setSelection(day - 1);
        startPeriod = existingCourse == null ? Math.max(1, presetPeriod) : existingCourse.getStartPeriod();
        duration = existingCourse == null ? 1 : existingCourse.getDuration();
        int limit = PreferenceUtils.getTotalPeriodCount(requireContext());
        retainedPeriod = existingCourse != null && occurrence == 0 && !ScheduleRules.validSpan(startPeriod, duration, limit);
        // Only the repair draft is bounded by today's picker, never the original course.
        startPeriod = Math.max(1, Math.min(startPeriod, limit));
        duration = Math.min(duration, limit - startPeriod + 1);
        if (savedInstanceState != null) {
            startPeriod = savedInstanceState.getInt(ARG_PERIOD, startPeriod);
            duration = savedInstanceState.getInt("duration", duration);
        }
        new CoursePeriodPicker(binding, startPeriod, duration, (first, count) -> {
            startPeriod = first;
            duration = count;
        });
        setupColorPicker();
        if (existingCourse == null) {
            binding.chipAll.setChecked(true);
        }

        if (savedInstanceState != null && savedInstanceState.getSerializable("extraSlots") instanceof List) {
            slots.clear();
            for (Object value : (List<?>)savedInstanceState.getSerializable("extraSlots"))
                if (value instanceof Course) slots.add((Course)value);
        }
        binding.addSlot.setVisibility(occurrence > 0 ? View.GONE : View.VISIBLE);
        binding.addSlot.setOnClickListener(v -> editSlot(null));
        binding.btnSave.setOnClickListener(v -> saveCourse());
        binding.btnDelete.setOnClickListener(v -> deleteCourse());
        if (getArguments() != null && getArguments().getBoolean(ARG_GROUPED)) {
            binding.formTitle.setText(R.string.edit_group_slot);
            binding.btnDelete.setText(R.string.delete_group_slot);
            binding.btnSave.setText(R.string.save_group_slot);
            binding.btnDelete.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                    .setMessage(R.string.confirm_group_slot)
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(R.string.delete_group_slot,(d,i) -> deleteCourse()).show());
        }

        binding.btnSave.setEnabled(false);
        executor.execute(() -> {
            Semester semester = repository.getActiveSemesterSync();
            java.util.Map<List<String>,Integer> colors = new java.util.HashMap<>();
            int autoColor = selectedColor;
            if (existingCourse == null && semester != null) {
                List<Course> courses = repository.getCoursesBySemesterSync(semester.getId());
                autoColor = ColorUtils.autoAssignColor(courses);
                for (Course row : courses) colors.putIfAbsent(ColorUtils.subjectKey(
                        row.getName(),row.getTeacher()),row.getColor());
            }
            final int finalColor = autoColor;

            main.post(() -> {
                if (binding == null || binding.getRoot() != view || !isAdded()) return;
                editingSemester = semester;
                binding.btnSave.setEnabled(true);
                if (existingCourse == null) {
                    android.text.TextWatcher watch = new android.text.TextWatcher() {
                        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                        public void onTextChanged(CharSequence s, int start, int before, int count) {}
                        public void afterTextChanged(android.text.Editable ignored) {
                            if (explicitColor || binding == null) return;
                            List<String> key=ColorUtils.subjectKey(binding.etName.getText().toString(),
                                    binding.etTeacher.getText().toString());
                            selectColor(colors.getOrDefault(key, finalColor));
                        }
                    };
                    binding.etName.addTextChangedListener(watch);
                    binding.etTeacher.addTextChangedListener(watch);
                    watch.afterTextChanged(binding.etName.getText());
                }
                setupWeekChips(semester);
                displaySlots();

                if (existingCourse != null) {
                    fillExistingData(existingCourse, semester);
                    if (semester != null && occurrence == 0) {
                        initialWeeks = selectedWeeks(semester);
                        setupRetention(semester);
                    }
                    binding.btnDelete.setVisibility(occurrence == 0 ? View.VISIBLE : View.GONE);
                    if (occurrence > 0) {
                        binding.weekPanel.setVisibility(View.GONE);
                        binding.customWeekGroup.setVisibility(View.GONE);
                        binding.btnSave.setText("仅调整第 " + occurrence + " 周");
                    } else if (occurrence == -1) binding.btnSave.setText("保存副本");
                }
            });
        });
    }

    private void setupRetention(Semester term) {
        retainedWeeks = !ScheduleRules.validWeeks(existingCourse.getWeekPattern(), term.getTotalWeeks());
        if (!retainedPeriod && !retainedWeeks) return;
        int start = existingCourse.getStartPeriod();
        binding.retainedInfo.setText(getString(R.string.retained_info, start,
                start + existingCourse.getDuration() - 1, existingCourse.getWeekPattern().toString()));
        binding.retainedInfo.setVisibility(View.VISIBLE);
        binding.adjustTerm.setVisibility(View.VISIBLE);
        binding.adjustTerm.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle("调整后重新打开课程，即可按新范围编辑")
                .setItems(new String[]{"调整学期", "调整作息"}, (d, i) -> {
                    if (i == 0) AddSemesterDialog.edit(this, term);
                    else new CourseTimeSettingsDialog().show(getChildFragmentManager(), "times");
                }).show());
        if (retainedPeriod) {
            binding.repairPeriod.setVisibility(View.VISIBLE);
            binding.periodControls.setVisibility(binding.repairPeriod.isChecked() ? View.VISIBLE : View.GONE);
            binding.repairPeriod.setOnCheckedChangeListener((v, checked) ->
                    binding.periodControls.setVisibility(checked ? View.VISIBLE : View.GONE));
        }
        if (retainedWeeks) {
            binding.repairWeeks.setVisibility(View.VISIBLE);
            binding.weekPanel.setVisibility(binding.repairWeeks.isChecked() ? View.VISIBLE : View.GONE);
            binding.repairWeeks.setOnCheckedChangeListener((v, checked) ->
                    binding.weekPanel.setVisibility(checked ? View.VISIBLE : View.GONE));
        }
    }

    private void setupDaySpinner() {
        String[] days = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
            android.R.layout.simple_spinner_dropdown_item, days);
        binding.spinnerDay.setAdapter(adapter);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(ARG_PERIOD, startPeriod);
        outState.putInt("duration", duration);
        outState.putSerializable("extraSlots", slots);
    }

    private void setupWeekChips(Semester semester) {
        binding.chipGroupWeek.setOnCheckedStateChangeListener((group, checked) -> updateWeekPattern(semester));
        updateWeekPattern(semester);
    }

    private void updateWeekPattern(Semester semester) {
        int checked = binding.chipGroupWeek.getCheckedChipId();
        boolean custom = checked == R.id.chip_custom;
        if (custom) {
            selectedPatternType = WeekPatternUtils.PRESET_CUSTOM;
            ensureCustomWeekChips(semester);
        } else if (checked == R.id.chip_odd) {
            selectedPatternType = WeekPatternUtils.PRESET_ODD;
        } else if (checked == R.id.chip_even) {
            selectedPatternType = WeekPatternUtils.PRESET_EVEN;
        } else {
            selectedPatternType = WeekPatternUtils.PRESET_ALL;
        }
        binding.customWeekGroup.setVisibility(custom ? View.VISIBLE : View.GONE);
    }

    private void ensureCustomWeekChips(Semester semester) {
        if (binding.customWeekGroup.getChildCount() != 0) return;
        int totalWeeks = semester != null ? semester.getTotalWeeks() : 16;
        for (int i = 1; i <= totalWeeks; i++) {
            Chip chip = new Chip(requireContext());
            chip.setText(String.valueOf(i));
            chip.setCheckable(true);
            chip.setTag(i);
            binding.customWeekGroup.addView(chip);
        }
    }

    private void setupColorPicker() {
        float density = getResources().getDisplayMetrics().density;
        int dotSize = (int) (30 * density);
        int margin = (int) (5 * density);

        selectedColor = (existingCourse != null) ? existingCourse.getColor() : ColorUtils.PREDEFINED_COLORS[0];

        for (int color : ColorUtils.PREDEFINED_COLORS) {
            GradientDrawable drawable = new GradientDrawable();
            drawable.setShape(GradientDrawable.OVAL);
            drawable.setColor(color);
            setColorStroke(drawable, color == selectedColor, density);

            View dot = new View(requireContext());
            ViewGroup.MarginLayoutParams params = new ViewGroup.MarginLayoutParams(dotSize, dotSize);
            params.setMargins(margin, margin, margin, margin);
            dot.setLayoutParams(params);
            dot.setBackground(drawable);
            dot.setElevation(2 * density);

            dot.setOnClickListener(v -> { explicitColor = true; selectColor(color); });
            binding.colorPicker.addView(dot);
        }
    }

    private void selectColor(int color) {
        if (selectedColor == color) return;
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < binding.colorPicker.getChildCount(); i++) {
            int swatch = ColorUtils.PREDEFINED_COLORS[i];
            if (swatch == selectedColor || swatch == color) {
                GradientDrawable dot = (GradientDrawable) binding.colorPicker.getChildAt(i).getBackground();
                setColorStroke(dot, swatch == color, density);
            }
        }
        selectedColor = color;
    }

    private static void setColorStroke(GradientDrawable dot, boolean selected, float density) {
        dot.setStroke(Math.round((selected ? 3f : 1.5f) * density), selected ? 0xFFFFFFFF : 0x33000000);
    }

    private void fillExistingData(Course course, Semester semester) {
        binding.etName.setText(course.getName());
        binding.etTeacher.setText(course.getTeacher());
        binding.etClassroom.setText(course.getClassroom());
        binding.etNotes.setText(course.getNotes());
        selectedColor = course.getColor();

        List<Integer> pattern = course.getWeekPattern();
        int totalWeeks = semester != null ? semester.getTotalWeeks() : 16;
        List<Integer> all = WeekPatternUtils.generatePattern(totalWeeks, WeekPatternUtils.PRESET_ALL, null);
        List<Integer> odd = WeekPatternUtils.generatePattern(totalWeeks, WeekPatternUtils.PRESET_ODD, null);
        List<Integer> even = WeekPatternUtils.generatePattern(totalWeeks, WeekPatternUtils.PRESET_EVEN, null);

        if (pattern.equals(all)) {
            binding.chipAll.setChecked(true);
        } else if (pattern.equals(odd)) {
            binding.chipOdd.setChecked(true);
        } else if (pattern.equals(even)) {
            binding.chipEven.setChecked(true);
        } else {
            binding.chipCustom.setChecked(true);

            for (int i = 0; i < binding.customWeekGroup.getChildCount(); i++) {
                Chip chip = (Chip) binding.customWeekGroup.getChildAt(i);
                if (pattern.contains(chip.getTag())) {
                    chip.setChecked(true);
                }
            }
        }
    }

    private void displaySlots() {
        binding.moreSlots.removeAllViews();
        if (editingSemester == null) return;
        for (Course slot : slots) {
            android.widget.Button row = new android.widget.Button(requireContext(),
                    null, android.R.attr.borderlessButtonStyle);
            int last = slot.getStartPeriod() + slot.getDuration() - 1;
            String span = slot.getDuration() == 1 ? getString(R.string.period_number,last)
                    : getString(R.string.period_range,slot.getStartPeriod(),last);
            row.setAllCaps(false);
            row.setText(getString(R.string.slot_summary,WeekPatternUtils.getDayName(slot.getDayOfWeek()),
                    span,slot.getClassroom(),WeekPatternUtils.formatForDisplay(slot.getWeekPattern(), editingSemester.getTotalWeeks())));
            row.setOnClickListener(v -> editSlot(slot));
            binding.moreSlots.addView(row);
        }
    }

    private void editSlot(Course previous) {
        if (editingSemester == null) return;
        Course slot = previous == null ? new Course() : previous.copy();
        if (previous == null) {
            slot.setDayOfWeek((binding.spinnerDay.getSelectedItemPosition()+1)%7+1);
            slot.setStartPeriod(startPeriod);
            slot.setDuration(duration);
            slot.setClassroom(binding.etClassroom.getText().toString().trim());
            slot.setWeekPattern(selectedWeeks(editingSemester));
        }
        SlotDialog.show(requireContext(), slot, editingSemester.getTotalWeeks(), previous != null, result -> {
            if (binding == null) return;
            if (result == null) slots.remove(previous);
            else if (previous == null) slots.add(result);
            else slots.set(slots.indexOf(previous), result);
            displaySlots();
        });
    }

    private List<Integer> selectedWeeks(Semester semester) {
        List<Integer> custom = new ArrayList<>();
        for (int i = 0; i < binding.customWeekGroup.getChildCount(); i++) {
            Chip chip = (Chip) binding.customWeekGroup.getChildAt(i);
            if (chip.isChecked()) custom.add((Integer) chip.getTag());
        }
        return WeekPatternUtils.generatePattern(semester.getTotalWeeks(), selectedPatternType, custom);
    }

    private void saveCourse() {
        String name = binding.etName.getText().toString().trim();
        String classroom = binding.etClassroom.getText().toString().trim();

        if (name.isEmpty()) {
            Toast.makeText(requireContext(), "请输入课程名称", Toast.LENGTH_SHORT).show();
            return;
        }
        if (classroom.isEmpty()) {
            Toast.makeText(requireContext(), "请输入上课地点", Toast.LENGTH_SHORT).show();
            return;
        }

        Semester semester = editingSemester;
        if (semester == null) {
            Toast.makeText(requireContext(), "请先创建学期", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean keepPeriod = retainedPeriod && !binding.repairPeriod.isChecked();
        boolean keepWeeks = retainedWeeks && !binding.repairWeeks.isChecked();
        if (!keepPeriod && !ScheduleRules.validSlot(binding.spinnerDay.getSelectedItemPosition() + 1, startPeriod,
                duration, PreferenceUtils.getTotalPeriodCount(requireContext()))) {
            Toast.makeText(requireContext(), "连课超出当天最后一节", Toast.LENGTH_SHORT).show();
            return;
        }
        List<Integer> finalWeeks = keepWeeks ? new ArrayList<>(existingCourse.getWeekPattern()) : selectedWeeks(semester);
        if (!retainedWeeks && finalWeeks.equals(initialWeeks))
            finalWeeks = new ArrayList<>(existingCourse.getWeekPattern());
        if (occurrence > 0) finalWeeks = Collections.singletonList(occurrence);
        if (!keepWeeks && !ScheduleRules.validWeeks(finalWeeks, semester.getTotalWeeks())) {
            Toast.makeText(requireContext(), "请选择至少一周", Toast.LENGTH_SHORT).show();
            return;
        }
        Course course = new Course();
        if (existingCourse != null && occurrence != -1) course.setId(existingCourse.getId());
        course.setName(name);
        course.setTeacher(binding.etTeacher.getText().toString().trim());
        course.setClassroom(classroom);
        course.setDayOfWeek(binding.spinnerDay.getSelectedItemPosition() + 1);
        course.setStartPeriod(keepPeriod ? existingCourse.getStartPeriod() : startPeriod);
        course.setDuration(keepPeriod ? existingCourse.getDuration() : duration);
        course.setWeekPattern(finalWeeks);
        course.setColor(selectedColor);
        course.setSemesterId(semester.getId());
        course.setNotes(binding.etNotes.getText().toString().trim());
        List<Course> extras = new ArrayList<>();
        List<Course> batch = new ArrayList<>();
        batch.add(course);
        for (Course slot : slots) {
            Course extra = course.copy();
            extra.setId(0);
            extra.setDayOfWeek(slot.getDayOfWeek());
            extra.setClassroom(slot.getClassroom());
            extra.setStartPeriod(slot.getStartPeriod());
            extra.setDuration(slot.getDuration());
            extra.setWeekPattern(slot.getWeekPattern());
            if (!ScheduleRules.fits(extra, semester.getTotalWeeks(), PreferenceUtils.getTotalPeriodCount(requireContext()))) {
                Toast.makeText(requireContext(), "请检查其他上课时间的节次和周次", Toast.LENGTH_LONG).show();
                return;
            }
            if (!findConflicts(extra, batch).isEmpty()) {
                Toast.makeText(requireContext(),"本次添加的上课时间重叠，请调整节次或周次",Toast.LENGTH_LONG).show();
                return;
            }
            batch.add(extra);
            extras.add(extra);
        }
        View root = binding.getRoot();
        binding.btnSave.setEnabled(false);
        executor.execute(() -> {
            List<Course> existing = new ArrayList<>(repository.getCoursesBySemesterSync(semester.getId()));
            if (course.getId() != 0) existing.removeIf(c -> c.getId() == course.getId());
            List<Course> conflicts = new ArrayList<>();
            for (Course item : batch) conflicts.addAll(findConflicts(item, existing));
            main.post(() -> {
                if (binding == null || binding.getRoot() != root || !isAdded() || isStateSaved()) return;
                if (conflicts.isEmpty()) {
                    doSaveCourse(course, extras);
                    return;
                }
                binding.btnSave.setEnabled(true);
                Course other = conflicts.get(0);
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.course_conflict_title)
                        .setMessage(getString(R.string.course_conflict_message, course.getName(), other.getName(),
                                WeekPatternUtils.getDayName(other.getDayOfWeek()), other.getStartPeriod(),
                                other.getStartPeriod() + other.getDuration() - 1))
                        .setPositiveButton("仍然保存", (d, w) -> doSaveCourse(course, extras))
                        .setNegativeButton("取消", null).show();
            });
        });
    }

    private List<Course> findConflicts(Course newCourse, List<Course> allCourses) {
        List<Course> result = new ArrayList<>();
        for (Course existing : allCourses) {
            if (io.github.link571.timetable.util.ScheduleRules.overlaps(newCourse, existing)) result.add(existing);
        }
        return result;
    }

    private void doSaveCourse(Course course, List<Course> extras) {
        if (binding == null) return;
        View root = binding.getRoot();
        binding.btnSave.setEnabled(false);
        repository.saveCourse(course, extras, occurrence, success -> {
            if (binding == null || binding.getRoot() != root || !isAdded()) return;
            if (success) dismissAllowingStateLoss();
            else {
                binding.btnSave.setEnabled(true);
                Toast.makeText(requireContext(), "保存失败，请检查当前学期", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void deleteCourse() {
        if (existingCourse != null) {
            repository.deleteCourse(existingCourse);
        }
        dismiss();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

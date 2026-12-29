package io.github.link571.timetable.ui.course;

import android.os.Bundle;
import android.text.TextUtils;
import android.widget.TextView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import io.github.link571.timetable.R;
import com.google.android.material.snackbar.Snackbar;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.ui.settings.AddSemesterDialog;
import io.github.link571.timetable.databinding.FragmentCourseManagementBinding;

public class CourseManagementFragment extends Fragment {

    private FragmentCourseManagementBinding binding;
    private CourseManagementViewModel viewModel;
    private CourseAdapter adapter;
    private boolean hasSemester;

    private void filter() {
        java.util.List<CourseGroup> all = viewModel.getGroups().getValue();
        if (all == null) return;
        String query = binding.search.getText().toString().trim();
        java.util.List<CourseGroup> matches = CourseGroup.search(all, query);
        adapter.submitList(matches);
        binding.courseCount.setText(getString(query.isEmpty() ? R.string.course_count : R.string.course_matches, matches.size()));
        binding.emptyCourses.setText(query.isEmpty() ? io.github.link571.timetable.R.string.empty_course_list : io.github.link571.timetable.R.string.no_results);
        binding.emptyCourses.setVisibility(matches.isEmpty() ? View.VISIBLE : View.GONE);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentCourseManagementBinding.inflate(inflater, container, false);
        // 适配状态栏：给根布局添加顶部内边距
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int statusBarHeight = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            v.setPadding(v.getPaddingLeft(), statusBarHeight, v.getPaddingRight(), v.getPaddingBottom());
            float density = getResources().getDisplayMetrics().density;
            int clearance = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom + Math.round(84 * density);
            clearance = Math.max(clearance, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
            View list = binding.rvCourseList;
            list.setPadding(list.getPaddingLeft(), 0, list.getPaddingRight(), clearance + Math.round(88 * density));
            android.view.ViewGroup.MarginLayoutParams fab = (android.view.ViewGroup.MarginLayoutParams)
                    binding.fabAddCourse.getLayoutParams();
            fab.bottomMargin = clearance + Math.round(12 * density);
            binding.fabAddCourse.setLayoutParams(fab);
            return insets;
        });
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(CourseManagementViewModel.class);

        adapter = new CourseAdapter((course, grouped) -> {
            CourseEditDialogFragment dialog = CourseEditDialogFragment.newInstance(course, 0, 0);
            if (grouped) dialog.requireArguments().putBoolean(CourseEditDialogFragment.ARG_GROUPED, true);
            dialog.show(getParentFragmentManager(), "CourseEditDialog");
        });
        int columns = getResources().getInteger(io.github.link571.timetable.R.integer.course_columns);
        binding.rvCourseList.setLayoutManager(new GridLayoutManager(requireContext(), columns));
        binding.rvCourseList.setAdapter(adapter);

        // Swipe to delete
        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) {
            @Override
            public int getSwipeDirs(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
                int position = holder.getAdapterPosition();
                if (position == RecyclerView.NO_POSITION || adapter.singleCourse(position) == null) return 0;
                return super.getSwipeDirs(recyclerView, holder);
            }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder,
                                  @NonNull RecyclerView.ViewHolder target) { return false; }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getAdapterPosition();
                if (position == RecyclerView.NO_POSITION) return;
                Course course = adapter.singleCourse(position);
                if (course == null) {
                    adapter.notifyItemChanged(position);
                    return;
                }
                viewModel.deleteCourse(course);
                showUndo(course);
            }
        }).attachToRecyclerView(binding.rvCourseList);

        binding.scanImport.setOnClickListener(v -> io.github.link571.timetable.recognition.ScanActivity.open(requireContext()));
        binding.fabAddCourse.setOnClickListener(v -> {
            if (!hasSemester) {
                AddSemesterDialog.show(this);
                return;
            }
            CourseEditDialogFragment dialog = CourseEditDialogFragment.newInstance(null, 0, 0);
            dialog.show(getParentFragmentManager(), "CourseEditDialog");
        });

        binding.search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(android.text.Editable s) { filter(); }
        });
        viewModel.getGroups().observe(getViewLifecycleOwner(), courses -> filter());

        viewModel.getActiveSemester().observe(getViewLifecycleOwner(), semester -> {
            hasSemester = semester != null;
            if (semester != null) {
                adapter.refreshTimes(requireContext());
                adapter.setTotalWeeks(semester.getTotalWeeks());
            }
        });
    }

    @Override public void onResume() {
        super.onResume();
        adapter.refreshTimes(requireContext());
    }

    private void showUndo(Course course) {
        // The glass bar is drawn above the fragment. The FAB already clears both bar modes.
        Snackbar undo = Snackbar.make(binding.getRoot(), getString(R.string.course_deleted, course.getName()), 5000)
                .setAnchorView(binding.fabAddCourse)
                .setBackgroundTint(requireContext().getColor(R.color.text_primary))
                .setTextColor(requireContext().getColor(R.color.surface_light))
                .setActionTextColor(requireContext().getColor(R.color.undo_action))
                .setAction(R.string.undo_delete, v -> viewModel.restore(course))
                .setTextMaxLines(2);
        undo.setAnchorViewLayoutListenerEnabled(true);
        TextView message = undo.getView().findViewById(com.google.android.material.R.id.snackbar_text);
        message.setEllipsize(TextUtils.TruncateAt.END);
        undo.show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

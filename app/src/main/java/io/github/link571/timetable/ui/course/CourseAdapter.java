package io.github.link571.timetable.ui.course;

import android.graphics.drawable.GradientDrawable;
import androidx.core.graphics.ColorUtils;
import io.github.link571.timetable.R;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.databinding.ItemCourseBinding;
import io.github.link571.timetable.util.WeekPatternUtils;

public class CourseAdapter extends ListAdapter<Course, CourseAdapter.CourseViewHolder> {

    private final OnCourseClickListener listener;
    private int totalWeeks = 16;

    public interface OnCourseClickListener {
        void onCourseClick(Course course);
    }

    public CourseAdapter(OnCourseClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    public void setTotalWeeks(int totalWeeks) {
        if (this.totalWeeks == totalWeeks) return;
        this.totalWeeks = totalWeeks;
        notifyItemRangeChanged(0, getItemCount());
    }

    private static final DiffUtil.ItemCallback<Course> DIFF_CALLBACK = new DiffUtil.ItemCallback<Course>() {
        @Override
        public boolean areItemsTheSame(@NonNull Course oldItem, @NonNull Course newItem) {
            return oldItem.getId() == newItem.getId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull Course oldItem, @NonNull Course newItem) {
            return oldItem.getName().equals(newItem.getName())
                && oldItem.getDayOfWeek() == newItem.getDayOfWeek()
                && oldItem.getStartPeriod() == newItem.getStartPeriod()
                    && oldItem.getDuration() == newItem.getDuration()
                    && java.util.Objects.equals(oldItem.getTeacher(), newItem.getTeacher())
                    && java.util.Objects.equals(oldItem.getNotes(), newItem.getNotes())
                    && oldItem.getClassroom().equals(newItem.getClassroom())
                    && oldItem.getWeekPattern().equals(newItem.getWeekPattern())
                    && oldItem.getColor() == newItem.getColor();
        }
    };

    @NonNull
    @Override
    public CourseViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemCourseBinding binding = ItemCourseBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
        return new CourseViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull CourseViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    public Course getCourseAt(int position) {
        return getItem(position);
    }

    class CourseViewHolder extends RecyclerView.ViewHolder {
        private final ItemCourseBinding binding;

        CourseViewHolder(ItemCourseBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Course course) {
            binding.tvCourseName.setText(course.getName());
            String teacher = course.getTeacher();
            String room = course.getClassroom();
            binding.tvTeacherRoom.setText(android.text.TextUtils.isEmpty(teacher) ? room
                    : android.text.TextUtils.isEmpty(room) ? teacher : teacher + "  ·  " + room);
            binding.colorDot.setText(WeekPatternUtils.getDayName(course.getDayOfWeek()));
            int start = course.getStartPeriod();
            binding.tvTimeInfo.setText(course.getDuration() == 1
                    ? itemView.getContext().getString(R.string.period_number, start)
                    : itemView.getContext().getString(R.string.period_range, start, start + course.getDuration() - 1));

            binding.tvWeekInfo.setText(WeekPatternUtils.formatForDisplay(
                course.getWeekPattern(), totalWeeks));

            GradientDrawable dot = (GradientDrawable) binding.colorDot.getBackground().mutate();
            int surface = itemView.getContext().getColor(R.color.surface_light);
            int ink = itemView.getContext().getColor(R.color.text_primary);
            dot.setColor(ColorUtils.blendARGB(surface, course.getColor(), .17f));
            binding.colorDot.setTextColor(ColorUtils.blendARGB(ink, course.getColor(), .36f));

            itemView.setOnClickListener(v -> listener.onCourseClick(course));
        }
    }
}

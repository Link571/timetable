package io.github.link571.timetable.ui.course;

import android.content.Context;
import android.view.View;
import android.text.SpannableString;
import android.text.style.RelativeSizeSpan;
import android.text.style.ForegroundColorSpan;
import io.github.link571.timetable.databinding.ItemCourseTimeBinding;
import io.github.link571.timetable.util.PreferenceUtils;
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

public class CourseAdapter extends ListAdapter<CourseGroup, CourseAdapter.CourseViewHolder> {

    private final OnCourseClickListener listener;
    private int totalWeeks = 16;

    public interface OnCourseClickListener {
        void onCourseClick(Course course, boolean grouped);
    }

    public CourseAdapter(OnCourseClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    private String[] times;

    void refreshTimes(Context context) {
        String[] updated = PreferenceUtils.getPeriodTimes(context);
        if (java.util.Arrays.equals(times, updated)) return;
        times = updated;
        notifyItemRangeChanged(0, getItemCount());
    }

    public void setTotalWeeks(int totalWeeks) {
        if (this.totalWeeks == totalWeeks) return;
        this.totalWeeks = totalWeeks;
        notifyItemRangeChanged(0, getItemCount());
    }

    private static final DiffUtil.ItemCallback<CourseGroup> DIFF_CALLBACK = new DiffUtil.ItemCallback<CourseGroup>() {
        @Override public boolean areItemsTheSame(@NonNull CourseGroup old, @NonNull CourseGroup next) {
            return old.sameSubject(next);
        }

        @Override public boolean areContentsTheSame(@NonNull CourseGroup old, @NonNull CourseGroup next) {
            return old.slots.equals(next.slots);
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

    Course singleCourse(int position) {
        CourseGroup group = getItem(position);
        return group.slots.size() == 1 ? group.slots.get(0) : null;
    }

    class CourseViewHolder extends RecyclerView.ViewHolder {
        private final ItemCourseBinding binding;

        CourseViewHolder(ItemCourseBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(CourseGroup group) {
            Context context = itemView.getContext();
            Course first = group.slots.get(0);
            boolean grouped = group.slots.size() > 1;
            binding.subjectMark.getBackground().mutate().setTint(first.getColor());
            binding.tvCourseName.setText(group.name);
            binding.teacher.setVisibility(group.teacher.isEmpty() ? View.GONE : View.VISIBLE);
            binding.teacher.setText(group.teacher);
            binding.slotCount.setText(context.getString(R.string.group_slot_count, group.slots.size()));
            binding.slotCount.setVisibility(grouped ? View.VISIBLE : View.GONE);
            itemView.setOnClickListener(grouped ? null : v -> listener.onCourseClick(first, false));
            itemView.setClickable(!grouped);

            if (times == null) times = PreferenceUtils.getPeriodTimes(context);
            LayoutInflater inflater = LayoutInflater.from(context);
            int count = group.slots.size();
            while (binding.slotList.getChildCount() > count) binding.slotList.removeViewAt(count);
            for (int i = 0; i < count; i++) {
                Course course = group.slots.get(i);
                ItemCourseTimeBinding row = i < binding.slotList.getChildCount()
                        ? ItemCourseTimeBinding.bind(binding.slotList.getChildAt(i))
                        : ItemCourseTimeBinding.inflate(inflater,binding.slotList,true);
                bindTime(context, row, course, times);
                row.getRoot().setOnClickListener(v -> listener.onCourseClick(course, grouped));
            }
        }

        private void bindTime(Context context, ItemCourseTimeBinding row, Course course, String[] times) {
            int surface = context.getColor(R.color.surface_light);
            int ink = context.getColor(R.color.text_primary);
            row.weekday.setText(WeekPatternUtils.getDayName(course.getDayOfWeek()));
            row.weekday.getBackground().mutate().setTint(ColorUtils.blendARGB(surface,course.getColor(),.17f));
            row.weekday.setTextColor(ColorUtils.blendARGB(ink,course.getColor(),.36f));

            int start = course.getStartPeriod();
            int end = start + course.getDuration() - 1;
            String label = start == end ? context.getString(R.string.period_number,start)
                    : context.getString(R.string.period_range,start,end);
            row.period.setText(label);
            if (start >= 1 && end <= times.length && end >= start) {
                String[] from = times[start-1].split("-");
                String[] to = times[end-1].split("-");
                if (from.length == 2 && to.length == 2) {
                    String clock = context.getString(R.string.group_slot_hours,from[0],to[1]);
                    SpannableString caption = new SpannableString(label + "   " + clock);
                    caption.setSpan(new RelativeSizeSpan(.86f),label.length(),caption.length(),0);
                    caption.setSpan(new ForegroundColorSpan(context.getColor(R.color.text_secondary)),
                            label.length(),caption.length(),0);
                    row.period.setText(caption);
                }
            }
            String weeks = WeekPatternUtils.formatForDisplay(course.getWeekPattern(), totalWeeks);
            if (end > times.length) weeks += " · 超出作息";
            if (!io.github.link571.timetable.util.ScheduleRules.validWeeks(course.getWeekPattern(), totalWeeks))
                weeks += " · 周次越界";
            row.detail.setText(course.getClassroom().isEmpty() ? weeks :
                    context.getString(R.string.group_slot_detail,course.getClassroom(),weeks));
        }
    }
}

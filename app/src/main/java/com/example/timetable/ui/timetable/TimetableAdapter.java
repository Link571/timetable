package com.example.timetable.ui.timetable;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import com.example.timetable.R;
import com.example.timetable.data.model.Course;
import com.example.timetable.databinding.FragmentTimetableBinding;
import com.example.timetable.util.PreferenceUtils;
import com.example.timetable.util.WeekPatternUtils;
import java.util.Calendar;
import java.util.List;

/** Each merged rectangle owns its full touch area, including the last period. */
final class TimetableAdapter {
    interface Listener { void open(int day, int period, Course course); }
    private final Listener listener;
    private final Context context;
    private final int text, secondary, surface, accent;

    TimetableAdapter(Context context, Listener listener) {
        this.listener = listener;
        this.context = context;
        text = context.getColor(R.color.text_primary);
        secondary = context.getColor(R.color.text_secondary);
        surface = context.getColor(R.color.surface_light);
        accent = PreferenceUtils.getThemeColor(context);
    }

    private int dp(float size) {
        return Math.round(size * context.getResources().getDisplayMetrics().density);
    }

    private TextView label(String value, int sp, int color) {
        TextView v = new TextView(context);
        v.setText(value);
        v.setTextColor(color);
        v.setTextSize(sp);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    private GradientDrawable tile(int color, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(10));
        if (selected) bg.setStroke(dp(2), accent);
        return bg;
    }

    private void place(FrameLayout grid, TextView v, int x, int y, int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w - dp(3), h - dp(3));
        lp.leftMargin = x + dp(1);
        lp.topMargin = y + dp(1);
        grid.addView(v, lp);
    }

    void render(FragmentTimetableBinding b, List<GridItem> rows, String[] dates, int today, int days) {
        int width = b.weekViewport.getWidth();
        if (width == 0 || rows == null) return;
        // Share the same pixel boundaries between the header and cells, including rounding.
        boolean wide = width >= dp(560);
        int axis = Math.min(width / 5, dp(wide ? 60 : days == 7 ? 40 : 44));
        int[] edges = new int[days + 1];
        for (int i = 0; i <= days; i++) edges[i] = axis + (width - axis) * i / days;
        int cell = edges[1] - axis;
        if (cell <= dp(3)) return;
        int height = dp((wide ? 74 : 60) * Math.max(1f, context.getResources().getConfiguration().fontScale));
        int gap = dp(wide ? 30 : 24);
        b.grid.removeAllViews();
        b.headerRow.removeAllViews();
        b.headerRow.addView(label("节次", wide ? 15 : 12, secondary), axis, -1);
        for (int d = 1; d <= days; d++) {
            String date = dates == null || dates[d] == null ? "" : dates[d];
            TextView header = label((d == today ? "今天" : WeekPatternUtils.getDayName(d)) + "\n" + date, wide ? 16 : cell < dp(48) ? 11 : 13, text);
            if (d == today) {
                header.setBackground(tile(ColorUtils.blendARGB(surface, accent, .19f), false));
                header.setTypeface(null, Typeface.BOLD);
            }
            b.headerRow.addView(header, edges[d] - edges[d - 1], -1);
        }
        String[] times = PreferenceUtils.getPeriodTimes(context);
        Calendar now = Calendar.getInstance();
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int y = dp(4);
        int[] occupiedUntil = new int[8];
        for (int i = 0; i < rows.size(); i++) {
            GridItem row = rows.get(i);
            if (row.period == 0) {
                TextView br = label(row.label, 12, secondary);
                br.setBackground(tile(context.getColor(R.color.surface_tint), false));
                place(b.grid, br, 0, y, width, gap);
                y += gap;
                continue;
            }
            String time = row.period <= times.length ? times[row.period - 1].split("-")[0] : "";
            place(b.grid, label(row.period + "\n" + time, wide ? 14 : 11, secondary), 0, y, axis, height);
            for (int d = 1; d <= days; d++) {
                if (occupiedUntil[d] > i) continue;
                List<Course> courses = row.at(d);
                int end = i + 1;
                while (!courses.isEmpty() && end < rows.size() && rows.get(end).at(d).equals(courses)) end++;
                occupiedUntil[d] = end;
                Course first = courses.isEmpty() ? null : courses.get(0);
                TextView v = label("", wide ? 16 : cell < dp(56) ? 11 : 13, text);
                v.setMaxLines(3);
                v.setEllipsize(android.text.TextUtils.TruncateAt.END);
                v.setPadding(dp(2), 0, dp(2), 0);
                if (first == null) {
                    v.setBackground(tile(d == today ? ColorUtils.blendARGB(surface, accent, .06f) : surface, false));
                    v.setContentDescription(WeekPatternUtils.getDayName(d) + "第" + row.period + "节，添加课程");
                } else {
                    boolean live = d == today && TimetableViewModel.inProgress(first, times, minute);
                    v.setBackground(tile(ColorUtils.blendARGB(surface, first.getColor(), .24f), live));
                    String room = courses.size() > 1 ? "共 " + courses.size() + " 门" : first.getClassroom();
                    SpannableString caption = new SpannableString(first.getName() + "\n" + room);
                    caption.setSpan(new StyleSpan(Typeface.BOLD), 0, first.getName().length(), 0);
                    caption.setSpan(new RelativeSizeSpan(.91f), first.getName().length()+1, caption.length(), 0);
                    v.setLineSpacing(dp(2), 1f);
                    v.setText(caption);
                    if (courses.size() == 1) v.setOnLongClickListener(view -> {
                        listener.open(0, 0, first);
                        return true;
                    });
                }
                int day = d;
                v.setOnClickListener(view -> listener.open(day, row.period, first));
                place(b.grid, v, edges[d - 1], y, edges[d] - edges[d - 1], height * (end - i));
            }
            y += height;
        }
    }
}

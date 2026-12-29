package io.github.link571.timetable.ui.course;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.widget.GridLayout;
import android.widget.TextView;

import io.github.link571.timetable.R;
import io.github.link571.timetable.databinding.DialogCourseEditBinding;
import io.github.link571.timetable.util.PreferenceUtils;

final class CoursePeriodPicker {
    interface Listener {
        void onSelection(int first, int count);
    }

    private final Context context;
    private final DialogCourseEditBinding form;
    private final Listener listener;
    private final String[] times;
    private final int total;
    private final int columns;
    private final ColorStateList colors;
    private int start;
    private int duration;

    CoursePeriodPicker(DialogCourseEditBinding form, int first, int count, Listener listener) {
        this.form = form;
        this.listener = listener;
        context = form.getRoot().getContext();
        total = PreferenceUtils.getTotalPeriodCount(context);
        times = PreferenceUtils.getPeriodTimes(context);
        colors = new ColorStateList(new int[][]{{android.R.attr.state_selected}, {}},
                new int[]{context.getColor(R.color.surface_light), context.getColor(R.color.text_primary)});
        android.content.res.Configuration config = context.getResources().getConfiguration();
        int capacity = (int) ((config.screenWidthDp - 64) / (60 * Math.max(1f, config.fontScale)));
        columns = Math.max(1, Math.min(total % 5 == 0 ? 5 : 4, capacity));
        form.startGrid.setColumnCount(columns);
        for (int i = 1; i <= total; i++) {
            int period = i;
            addTile(form.startGrid, period, true).setOnClickListener(v -> selectStart(period, true));
        }
        duration = Math.max(1, count);
        selectStart(Math.max(1, Math.min(total, first)), false);
    }

    private void selectStart(int first, boolean user) {
        start = first;
        for (int i = 0; i < total; i++) {
            form.startGrid.getChildAt(i).setSelected(i + 1 == start);
        }
        int available = Math.min(4, total - start + 1);
        form.endGrid.removeAllViews();
        form.endGrid.setColumnCount(Math.max(1, Math.min(columns == 3 && available == 4 ? 2 : columns, available)));
        for (int i = 0; i < available; i++) {
            int count = i + 1;
            addTile(form.endGrid, start + i, false).setOnClickListener(v -> selectDuration(count, true));
        }
        selectDuration(Math.min(duration, available), user);
    }

    private void selectDuration(int count, boolean user) {
        duration = count;
        int end = start + count - 1;
        for (int i = 0; i < form.endGrid.getChildCount(); i++) {
            form.endGrid.getChildAt(i).setSelected(i + 1 == count);
        }
        String range = count == 1 ? context.getString(R.string.period_number, start)
                : context.getString(R.string.period_span_summary,
                        context.getString(R.string.period_range, start, end), count);
        String from = clock(start, true);
        String to = clock(end, false);
        form.periodSummary.setText(from.isEmpty() || to.isEmpty() ? range
                : context.getString(R.string.period_clock_summary, range, from, to));
        if (user) listener.onSelection(start, count);
    }

    private String clock(int period, boolean first) {
        if (period < 1 || period > times.length) return "";
        String[] parts = times[period - 1].split("-");
        return parts.length == 2 ? parts[first ? 0 : 1].trim() : "";
    }

    private TextView addTile(GridLayout grid, int period, boolean first) {
        TextView tile = new TextView(context);
        String label = context.getString(R.string.period_tile, period);
        String time = clock(period, first);
        if (time.isEmpty()) {
            tile.setText(label);
        } else {
            SpannableString text = new SpannableString(label + "\n" + time);
            text.setSpan(new RelativeSizeSpan(0.85f), label.length() + 1, text.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            tile.setText(text);
        }
        tile.setContentDescription(context.getString(first ? R.string.period_start : R.string.period_end, period)
                + " " + time);
        tile.setGravity(Gravity.CENTER);
        tile.setTextSize(14);
        tile.setTextColor(colors);
        tile.setBackgroundResource(R.drawable.course_period_tile);
        tile.setFocusable(true);
        float density = context.getResources().getDisplayMetrics().density;
        tile.setMinHeight(Math.round(52 * density));
        int gap = Math.round(3 * density);
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        params.width = 0;
        params.setMargins(gap, gap, gap, gap);
        grid.addView(tile, params);
        return tile;
    }
}

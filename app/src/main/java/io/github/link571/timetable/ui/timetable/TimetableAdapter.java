package io.github.link571.timetable.ui.timetable;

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
import io.github.link571.timetable.R;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.databinding.FragmentTimetableBinding;
import io.github.link571.timetable.util.PreferenceUtils;
import io.github.link571.timetable.util.WeekPatternUtils;
import java.util.Calendar;
import java.util.List;

/** Each merged rectangle owns its full touch area, including the last period. */
final class TimetableAdapter {
    interface Listener { void open(int day, int period, Course course); }
    private final io.github.link571.timetable.ui.settings.GridStyle style;
    // A cell belongs to a fixed day and period. Only the content and span change between weeks.
    private static final class Cell {
        final TextView view;
        Course first;
        int count = -1;
        boolean active, live, today;
        Cell(TextView view) { this.view = view; }
    }

    private Cell[][] cells;
    private int layoutWidth, layoutDays;
    private String[] layoutTimes;
    private int[] layoutPeriods;
    private String[] headerDates;
    private int headerToday = -1;

    private boolean matchesLayout(int width, int days, List<GridItem> rows, String[] times) {
        if (layoutWidth != width || layoutDays != days || !java.util.Arrays.equals(layoutTimes, times)
                || layoutPeriods == null || layoutPeriods.length != rows.size()) return false;
        for (int i = 0; i < rows.size(); i++) {
            if (layoutPeriods[i] != rows.get(i).period) return false;
        }
        return true;
    }

    private final Listener listener;
    private final Context context;
    private final int text, secondary, surface, accent;

    TimetableAdapter(Context context, Listener listener) {
        this.listener = listener;
        this.context = context;
        style = new io.github.link571.timetable.ui.settings.GridStyle(context);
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

    // Preserve a two-line date/time label even with seven columns and a wider font.
    private void fitLabel(TextView label, int width, int height) {
        float longest = 1f;
        for (String line : label.getText().toString().split("\n")) {
            longest = Math.max(longest, label.getPaint().measureText(line));
        }
        float ratio = Math.min((width - dp(3)) / longest, (height - dp(4)) / (2f * label.getLineHeight()));
        if (ratio < 1f) label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, label.getTextSize() * ratio);
    }

    private GradientDrawable tile(int color, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(style.radius));
        if (selected) bg.setStroke(dp(2), accent);
        return bg;
    }

    private void place(FrameLayout grid, TextView v, int x, int y, int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w - dp(style.spacing), h - dp(style.spacing));
        lp.leftMargin = x + dp(style.spacing/2f);
        lp.topMargin = y + dp(style.spacing/2f);
        grid.addView(v, lp);
    }

    void render(FragmentTimetableBinding b, List<GridItem> rows, String[] dates, int today, int days, int week) {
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
        String[] times = PreferenceUtils.getPeriodTimes(context);
        int[] counts = PreferenceUtils.getPeriodCounts(context);
        boolean rebuild = !matchesLayout(width, days, rows, times);
        if (rebuild) {
            b.grid.removeAllViews();
            cells = new Cell[rows.size()][days + 1];
            layoutWidth = width;
            layoutDays = days;
            layoutTimes = times;
            layoutPeriods = new int[rows.size()];
            for (int i = 0; i < rows.size(); i++) layoutPeriods[i] = rows.get(i).period;
        }
        if (rebuild || today != headerToday || !java.util.Arrays.equals(headerDates, dates)) {
            headerToday = today;
            headerDates = dates;
            b.headerRow.removeAllViews();
            b.headerRow.addView(label("节次", wide ? 15 : 12, secondary), axis, -1);
            for (int d = 1; d <= days; d++) {
                String date = dates == null || dates[d] == null ? "" : dates[d];
                TextView header = label((d == today ? "今天" : WeekPatternUtils.getDayName(d)) + "\n" + date, wide ? 16 : cell < dp(48) ? 11 : 13, text);
                if (d == today) {
                    header.setBackground(tile(ColorUtils.blendARGB(surface, accent, .19f), false));
                    header.setTypeface(header.getTypeface(), Typeface.BOLD);
                }
                fitLabel(header, edges[d] - edges[d - 1], dp(52));
                b.headerRow.addView(header, edges[d] - edges[d - 1], -1);
            }
        }
        Calendar now = Calendar.getInstance();
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int y = dp(4);
        int[] occupiedUntil = new int[8];
        for (int i = 0; i < rows.size(); i++) {
            GridItem row = rows.get(i);
            if (row.period == 0) {
                if (!rebuild) { y += gap; continue; }
                TextView br = label(row.label, 12, secondary);
                br.setBackground(tile(context.getColor(R.color.surface_tint), false));
                place(b.grid, br, 0, y, width, gap);
                y += gap;
                continue;
            }
            if (rebuild) {
                String time = row.period <= times.length ? times[row.period - 1].split("-")[0] : "";
                TextView periodLabel = label(row.period + "\n" + time, wide ? 14 : 11, secondary);
                fitLabel(periodLabel, axis - dp(3), height);
                place(b.grid, periodLabel, 0, y, axis, height);
            }
            for (int d = 1; d <= days; d++) {
                Cell slot = cells[i][d];
                if (occupiedUntil[d] > i) {
                    if (slot != null) slot.view.setVisibility(android.view.View.GONE);
                    continue;
                }
                List<Course> courses = row.at(d);
                int end = i + 1;
                while (!courses.isEmpty() && end < rows.size() && rows.get(end).at(d).equals(courses)) end++;
                occupiedUntil[d] = end;
                Course first = courses.isEmpty() ? null : courses.get(0);
                int span = height * (end - i);
                if (slot == null) {
                    TextView created = label("", wide ? 16 : cell < dp(56) ? 11 : 13, text);
                    created.setMaxLines(3);
                    created.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    created.setPadding(dp(2), 0, dp(2), 0);
                    created.setLineSpacing(dp(2), 1f);
                    place(b.grid, created, edges[d - 1], y, edges[d] - edges[d - 1], span);
                    cells[i][d] = slot = new Cell(created);
                }
                TextView v = slot.view;
                v.setVisibility(android.view.View.VISIBLE);
                if (v.getLayoutParams().height != span - dp(style.spacing)) {
                    v.getLayoutParams().height = span - dp(style.spacing);
                    v.requestLayout();
                }
                boolean active = first != null && WeekPatternUtils.isActiveInWeek(first.getWeekPattern(), week);
                boolean live = active && d == today && TimetableViewModel.inProgress(first, times, minute, counts);
                boolean highlight = first == null && d == today;
                if (slot.first == first && slot.count == courses.size() && slot.active == active
                        && slot.live == live && slot.today == highlight) continue;
                slot.first = first;
                slot.count = courses.size();
                slot.active = active;
                slot.live = live;
                slot.today = highlight;
                v.setOnLongClickListener(null);
                v.setLongClickable(false);
                v.setTextColor(text);
                v.setContentDescription(null);
                if (first == null) {
                    v.setText("");
                    v.setBackground(tile(style.fill(d == today ? ColorUtils.blendARGB(surface, accent, .06f) : surface, true), false));
                    v.setContentDescription(WeekPatternUtils.getDayName(d) + "第" + row.period + "节，添加课程");
                } else {
                    v.setBackground(tile(style.fill(ColorUtils.blendARGB(surface, first.getColor(), active ? .24f : .07f), false), live));
                    String room = courses.size() > 1 ? "共 " + courses.size() + " 门" : first.getClassroom();
                    String title = active ? first.getName() : context.getString(R.string.off_week_badge);
                    String detail = active ? (style.hideRoom && courses.size() == 1 ? "" : room) : first.getName();
                    SpannableString caption = new SpannableString(title + "\n" + detail);
                    if (active) {
                        caption.setSpan(new StyleSpan(Typeface.BOLD), 0, title.length(), 0);
                    } else {
                        float scale = (edges[d] - edges[d - 1] - dp(9)) / v.getPaint().measureText(title);
                        caption.setSpan(new RelativeSizeSpan(Math.max(.5f, Math.min(.9f, scale))), 0, title.length(), 0);
                        v.setTextColor(secondary);
                    }
                    caption.setSpan(new RelativeSizeSpan(.91f), title.length() + 1, caption.length(), 0);
                    v.setText(detail.isEmpty() ? title : caption);
                    if (courses.size() == 1) v.setOnLongClickListener(view -> {
                        listener.open(0, 0, first);
                        return true;
                    });
                }
                int day = d;
                v.setOnClickListener(view -> listener.open(day, row.period, first));
            }
            y += height;
        }
    }
}

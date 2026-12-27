package io.github.link571.timetable.ui.timetable;

import io.github.link571.timetable.data.model.Course;
import java.util.ArrayList;
import java.util.List;

public final class GridItem {
    public final int period;
    public final String label;
    private final List<List<Course>> slots = new ArrayList<>(8);

    private GridItem(int period, String label) {
        this.period = period;
        this.label = label;
        for (int i = 0; i <= 7; i++) slots.add(new ArrayList<>());
    }

    public List<Course> at(int day) { return slots.get(day); }
    public static GridItem period(int period) { return new GridItem(period, null); }
    public static GridItem breakRow(String label) { return new GridItem(0, label); }
}

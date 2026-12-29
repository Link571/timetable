package io.github.link571.timetable.repository;

import android.content.Context;
import android.net.Uri;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.util.DateUtils;
import io.github.link571.timetable.util.PreferenceUtils;
import io.github.link571.timetable.util.ScheduleRules;
import io.github.link571.timetable.util.SpecialDays;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Portable schedule only. Alarm settings and local database IDs stay on the device. */
public final class SemesterArchive {
    static final int MAX_COURSES = 2000;
    static final int LIMIT = 2 * 1024 * 1024;
    private final Context context;
    private final AppDatabase db;

    public SemesterArchive(Context context) {
        this.context = context.getApplicationContext();
        db = AppDatabase.getInstance(context);
    }

    private JSONObject snapshot() throws JSONException {
        Semester s = db.semesterDao().getActiveSemesterSync();
        if (s == null) throw new IllegalStateException("请先创建学期");
        return snapshot(s);
    }

    JSONObject snapshot(Semester s) throws JSONException {
        List<Course> rows = db.courseDao().getCoursesBySemesterSync(s.getId());
        if (rows.size() > MAX_COURSES) throw new IllegalArgumentException("单学期最多导出 2000 条安排，请先拆分学期");
        return encode(s, rows).put("schedule", s.scheduleJson == null
                ? new JSONArray(PreferenceUtils.snapshot(PreferenceUtils.getPeriodCounts(context), PreferenceUtils.getPeriodTimes(context)))
                : new JSONArray(s.scheduleJson))
                .put("specialDays", new JSONObject(SpecialDays.rules(s)));
    }

    static JSONObject encode(Semester s, List<Course> courses) throws JSONException {
        JSONArray entries = new JSONArray();
        for (Course c : courses) {
            entries.put(new JSONObject().put("name", c.getName()).put("room", c.getClassroom())
                    .put("teacher", c.getTeacher()).put("notes", c.getNotes()).put("color", c.getColor())
                    .put("day", c.getDayOfWeek()).put("start", c.getStartPeriod()).put("duration", c.getDuration())
                    .put("weeks", new JSONArray(c.getWeekPattern())));
        }
        return new JSONObject().put("format", 2).put("semester", s.getName())
                .put("monday", DateUtils.civilDate(DateUtils.inferMonday(s.getStartDate())))
                .put("weeks", s.getTotalWeeks()).put("courses", entries);
    }

    public void exportTo(Uri uri) throws IOException, JSONException {
        JSONObject data = snapshot();
        byte[] bytes = serialize(data, LIMIT);
        parse(new JSONObject(new String(bytes, StandardCharsets.UTF_8)), "");
        write(uri, bytes);
    }

    static byte[] serialize(JSONObject data, int max) throws JSONException {
        byte[] bytes = data.toString(2).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > max) throw new IllegalArgumentException("文件超出容量限制，请减少内容后重试");
        return bytes;
    }

    void write(Uri uri, byte[] bytes) throws IOException {
        try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new IOException();
            out.write(bytes);
        }
    }

    public void copy() throws JSONException {
        Preview preview = parse(snapshot(), " · 副本");
        restore(preview, PreferenceUtils.getPeriodCounts(context), PreferenceUtils.getPeriodTimes(context), true);
    }

    public Preview importFrom(Uri uri) throws IOException, JSONException {
        return parse(read(uri, LIMIT), " · 导入");
    }

    JSONObject read(Uri uri, int max) throws IOException, JSONException {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int size;
            while ((size = in.read(chunk)) != -1) {
                if (buffer.size() + size > max) throw new IOException();
                buffer.write(chunk, 0, size);
            }
            return new JSONObject(buffer.toString("UTF-8"));
        }
    }

    public static final class Preview {
        public final Semester term;
        public final List<Course> courses;
        public boolean legacy;
        public int[] counts;
        public String[] times;
        public final java.util.Map<String,Integer> rules = new java.util.LinkedHashMap<>();
        public boolean hasRules;

        void readExtras(JSONObject data) throws JSONException {
            if (data.has("schedule")) {
                JSONArray schedule = data.getJSONArray("schedule");
                counts = new int[3];
                int total = 0;
                for (int i = 0; i < 3; i++) {
                    int count = integer(schedule.get(i));
                    if (count < 1 || count > 10) throw new JSONException("section");
                    counts[i] = count;
                    total += count;
                }
                if (schedule.length() != total + 3) throw new JSONException("periods");
                times = new String[total];
                for (int i = 0; i < total; i++) times[i] = schedule.getString(i+3);
                if (ScheduleRules.invalidPeriod(times) != 0) throw new JSONException("schedule");
            }
            hasRules = data.has("specialDays");
            if (!hasRules) return;
            JSONObject days = data.getJSONObject("specialDays");
            java.util.TreeMap<Integer,Integer> ranges = new java.util.TreeMap<>();
            for (java.util.Iterator<String> it = days.keys(); it.hasNext();) {
                String key = it.next();
                String[] parts = key.split("-",3);
                if (parts.length < 2) throw new JSONException("special day");
                int first = dateKey(parts[0]), last = dateKey(parts[1]);
                int from = integer(days.get(key));
                if (from != 0) dateKey(Integer.toString(from));
                if (last < first || (from != 0 && (first != last || from == first)))
                    throw new JSONException("date range");
                java.util.Map.Entry<Integer,Integer> previous = ranges.floorEntry(last);
                if (previous != null && previous.getValue() >= first) throw new JSONException("overlap");
                ranges.put(first,last);
                rules.put(parts.length == 2 ? key + (from == 0 ? "-停课" : "-补课") : key, from);
            }
        }

        private static int dateKey(String text) throws JSONException {
            if (!text.matches("[0-9]{8}")) throw new JSONException("date");
            java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US);
            format.setLenient(false);
            if (format.parse(text,new java.text.ParsePosition(0)) == null) throw new JSONException("date");
            return Integer.parseInt(text);
        }


        Preview(Semester term, List<Course> courses, boolean legacy) {
            this.term = term;
            this.courses = courses;
            this.legacy = legacy;
        }
    }

    static int integer(Object value) throws JSONException {
        if (!(value instanceof Number)) throw new JSONException("expected integer");
        Number n = (Number) value;
        if (n.doubleValue() != n.intValue()) throw new JSONException("invalid integer");
        return n.intValue();
    }

    static Preview parse(JSONObject data, String suffix) throws JSONException {
        int weeks = integer(data.get("weeks"));
        String name = data.getString("semester").trim();
        int format = integer(data.get("format"));
        if ((format != 1 && format != 2) || weeks < 1 || weeks > 52 || name.isEmpty()) throw new JSONException("semester");
        Semester s = new Semester();
        s.setName(name + suffix);
        s.setStartDate(format == 1 ? DateUtils.inferMonday(data.getLong("monday"))
                : DateUtils.parseMonday(data.getString("monday")));
        s.setTotalWeeks(weeks);
        s.setActive(true);
        List<Course> courses = new ArrayList<>();
        JSONArray entries = data.getJSONArray("courses");
        if (entries.length() > MAX_COURSES) throw new JSONException("courses");
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            Course c = new Course();
            c.setName(entry.getString("name").trim());
            c.setClassroom(entry.getString("room").trim());
            c.setTeacher(entry.optString("teacher"));
            c.setNotes(entry.optString("notes"));
            c.setColor(entry.getInt("color") | 0xff000000);
            c.setDayOfWeek(integer(entry.get("day")));
            c.setStartPeriod(integer(entry.get("start")));
            c.setDuration(integer(entry.get("duration")));
            if (c.getName().isEmpty() || c.getClassroom().isEmpty())
                throw new JSONException("course");
            List<Integer> pattern = new ArrayList<>();
            JSONArray list = entry.getJSONArray("weeks");
            if (list.length() < 1 || list.length() > 52) throw new JSONException("weeks");
            for (int w = 0; w < list.length(); w++) {
                int week = integer(list.get(w));
                if (week < 1 || week > 52 || pattern.contains(week)) throw new JSONException("week");
                pattern.add(week);
            }
            c.setWeekPattern(pattern);
            if (!ScheduleRules.fits(c, 52, 30)) throw new JSONException("course");
            courses.add(c);
        }
        Preview preview = new Preview(s, courses, format == 1);
        preview.readExtras(data);
        return preview;
    }

    public int restore(Preview preview, int[] counts, String[] times, boolean confirmedWarnings) {
        Semester s = preview.term;
        List<Course> courses = preview.courses;
        if (s.getTotalWeeks() < 1 || s.getTotalWeeks() > 52 || times.length < 1 || times.length > 30
                || counts.length != 3 || counts[0] + counts[1] + counts[2] != times.length
                || ScheduleRules.invalidPeriod(times) != 0) throw new IllegalArgumentException("作息无效");
        if (!confirmedWarnings && !ArchiveReview.check(courses, s.getTotalWeeks(), times.length).issues.isEmpty())
            throw new IllegalStateException("请先确认超出范围或时间冲突的课程");
        preview.counts = counts;
        preview.times = times;
        return restoreAll(java.util.Collections.singletonList(preview), 0);
    }

    int restoreAll(List<Preview> entries, int activeIndex) {
        List<Integer> ids = new ArrayList<>();
        db.runInTransaction(() -> {
            db.semesterDao().deactivateAll();
            for (int i = 0; i < entries.size(); i++) {
                Preview entry = entries.get(i);
                Semester term = entry.term;
                term.setActive(i == activeIndex);
                term.setCurrentWeek(DateUtils.calculateCurrentWeek(term.getStartDate(), term.getTotalWeeks()));
                term.scheduleJson = PreferenceUtils.snapshot(entry.counts, entry.times);
                term.specialDaysJson = new JSONObject(entry.rules).toString();
                int id = (int) db.semesterDao().insert(term);
                ids.add(id);
                for (Course c : entry.courses) {
                    c.setSemesterId(id);
                    db.courseDao().insert(c);
                }
            }
        });
        int newId = ids.get(activeIndex);
        PreferenceUtils.cacheActive(context, db.semesterDao().getByIdSync(newId));
        TimetableRepository.getInstance(context).refreshSchedule();
        return newId;
    }
}

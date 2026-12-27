package io.github.link571.timetable.repository;

import android.content.Context;
import android.net.Uri;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.util.DateUtils;
import io.github.link571.timetable.util.PreferenceUtils;
import io.github.link571.timetable.util.ScheduleRules;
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
    private static final int LIMIT = 2 * 1024 * 1024;
    private final Context context;
    private final AppDatabase db;

    public SemesterArchive(Context context) {
        this.context = context.getApplicationContext();
        db = AppDatabase.getInstance(context);
    }

    private JSONObject snapshot() throws JSONException {
        Semester s = db.semesterDao().getActiveSemesterSync();
        if (s == null) throw new IllegalStateException("请先创建学期");
        return encode(s, db.courseDao().getCoursesBySemesterSync(s.getId()));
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
        byte[] bytes = snapshot().toString(2).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > LIMIT) throw new IOException();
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
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int size;
            while ((size = in.read(chunk)) != -1) {
                if (buffer.size() + size > LIMIT) throw new IOException();
                buffer.write(chunk, 0, size);
            }
            return parse(new JSONObject(buffer.toString("UTF-8")), " · 导入");
        }
    }

    public static final class Preview {
        public final Semester term;
        public final List<Course> courses;
        public boolean legacy;

        Preview(Semester term, List<Course> courses, boolean legacy) {
            this.term = term;
            this.courses = courses;
            this.legacy = legacy;
        }
    }

    private static int integer(Object value) throws JSONException {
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
        if (entries.length() > 2000) throw new JSONException("courses");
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
            if (c.getName().isEmpty() || c.getClassroom().isEmpty() || c.getDayOfWeek() < 1 || c.getDayOfWeek() > 7
                    || c.getDuration() > 4 || !ScheduleRules.validSpan(c.getStartPeriod(), c.getDuration(), 30))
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
            courses.add(c);
        }
        return new Preview(s, courses, format == 1);
    }

    public void restore(Preview preview, int[] counts, String[] times, boolean confirmedWarnings) {
        Semester s = preview.term;
        List<Course> courses = preview.courses;
        if (s.getTotalWeeks() < 1 || s.getTotalWeeks() > 52 || times.length < 1 || times.length > 30
                || counts.length != 3 || counts[0] + counts[1] + counts[2] != times.length
                || ScheduleRules.invalidPeriod(times) != 0) throw new IllegalArgumentException("作息无效");
        if (!confirmedWarnings && !ArchiveReview.check(courses, s.getTotalWeeks(), times.length).issues.isEmpty())
            throw new IllegalStateException("请先确认超出范围或时间冲突的课程");
        s.setCurrentWeek(DateUtils.calculateCurrentWeek(s.getStartDate(), s.getTotalWeeks()));
        int newId = db.runInTransaction(() -> {
            db.semesterDao().deactivateAll();
            int id = (int) db.semesterDao().insert(s);
            for (Course c : courses) {
                c.setSemesterId(id);
                db.courseDao().insert(c);
            }
            return id;
        });
        PreferenceUtils.selectSchedule(context, newId, counts, times);
        TimetableRepository.getInstance(context).refreshSchedule();
    }
}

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
        JSONArray entries = new JSONArray();
        for (Course c : db.courseDao().getCoursesBySemesterSync(s.getId())) {
            entries.put(new JSONObject().put("name", c.getName()).put("room", c.getClassroom())
                    .put("teacher", c.getTeacher()).put("notes", c.getNotes()).put("color", c.getColor())
                    .put("day", c.getDayOfWeek()).put("start", c.getStartPeriod()).put("duration", c.getDuration())
                    .put("weeks", new JSONArray(c.getWeekPattern())));
        }
        return new JSONObject().put("format", 1).put("semester", s.getName()).put("monday", s.getStartDate())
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

    public void copy() throws JSONException { restore(snapshot(), " · 副本"); }

    public void importFrom(Uri uri) throws IOException, JSONException {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int size;
            while ((size = in.read(chunk)) != -1) {
                if (buffer.size() + size > LIMIT) throw new IOException();
                buffer.write(chunk, 0, size);
            }
            restore(new JSONObject(buffer.toString("UTF-8")), " · 导入");
        }
    }

    private void restore(JSONObject data, String suffix) throws JSONException {
        int weeks = data.getInt("weeks");
        String name = data.getString("semester").trim();
        if (data.getInt("format") != 1 || weeks < 1 || weeks > 52 || name.isEmpty()) throw new JSONException("semester");
        Semester s = new Semester();
        s.setName(name + suffix);
        s.setStartDate(DateUtils.getNearestMonday(data.getLong("monday")));
        s.setTotalWeeks(weeks);
        s.setCurrentWeek(DateUtils.calculateCurrentWeek(s.getStartDate(), weeks));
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
            c.setDayOfWeek(entry.getInt("day"));
            c.setStartPeriod(entry.getInt("start"));
            c.setDuration(entry.getInt("duration"));
            if (c.getName().isEmpty() || c.getClassroom().isEmpty() || c.getDayOfWeek() < 1 || c.getDayOfWeek() > 7
                    || c.getDuration() > 4 || !ScheduleRules.validSpan(c.getStartPeriod(), c.getDuration(), 30))
                throw new JSONException("course");
            List<Integer> pattern = new ArrayList<>();
            JSONArray list = entry.getJSONArray("weeks");
            if (list.length() < 1 || list.length() > 52) throw new JSONException("weeks");
            for (int w = 0; w < list.length(); w++) {
                int week = list.getInt(w);
                if (week < 1 || week > 52 || pattern.contains(week)) throw new JSONException("week");
                pattern.add(week);
            }
            c.setWeekPattern(pattern);
            courses.add(c);
        }
        db.runInTransaction(() -> {
            db.semesterDao().deactivateAll();
            int id = (int) db.semesterDao().insert(s);
            for (Course c : courses) {
                c.setSemesterId(id);
                db.courseDao().insert(c);
            }
            PreferenceUtils.selectSchedule(context, id, PreferenceUtils.getPeriodCounts(context),
                    PreferenceUtils.getPeriodTimes(context));
        });
        TimetableRepository.getInstance(context).refreshSchedule();
    }
}

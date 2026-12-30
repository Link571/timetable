package io.github.link571.timetable.repository;

import android.content.Context;
import android.net.Uri;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.util.PreferenceUtils;
import io.github.link571.timetable.util.SpecialDays;
import io.github.link571.timetable.util.TeachingCalendar;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

/** RFC 5545. One event per actual occurrence, including make-up lessons. */
public final class CalendarExport {
    private CalendarExport() {}

    public static int export(Context context, Uri uri) throws IOException {
        AppDatabase db = AppDatabase.getInstance(context);
        Semester term = db.semesterDao().getActiveSemesterSync();
        if (term == null) throw new IllegalStateException();
        List<Course> courses = db.courseDao().getCoursesBySemesterSync(term.getId());
        try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new IOException();
            try (Writer writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
                return write(writer, term, courses, SpecialDays.load(context, term),
                        PreferenceUtils.timesFor(context, term), System.currentTimeMillis());
            }
        }
    }

    static int write(Writer writer, Semester term, List<Course> rows, SpecialDays days,
                     String[] times, long now) throws IOException {
        SimpleDateFormat utc = new SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT);
        utc.setTimeZone(TimeZone.getTimeZone("UTC"));
        String stamp = utc.format(new Date(now));
        writer.write("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Link571//Timetable//ZH\r\n");
        int count = TeachingCalendar.visit(term, rows, days, times, (course, day, start, end) -> {
            writer.write("BEGIN:VEVENT\r\nUID:" + term.getId() + "-" + course.getId() + "-" + day
                    + "@io.github.link571.timetable\r\nDTSTAMP:" + stamp
                    + "\r\nDTSTART:" + utc.format(new Date(start))
                    + "\r\nDTEND:" + utc.format(new Date(end)) + "\r\n");
            field(writer, "SUMMARY", course.getName());
            field(writer, "LOCATION", course.getClassroom());
            writer.write("END:VEVENT\r\n");
        });
        writer.write("END:VCALENDAR\r\n");
        return count;
    }

    private static void field(Writer out, String key, String value) throws IOException {
        String text = key + ":" + value.replace("\\","\\\\").replace("\r\n","\n")
                .replace('\r','\n').replace("\n","\\n").replace(",","\\,").replace(";","\\;");
        int bytes = 0;
        for (int i=0; i<text.length();) {
            int cp = text.codePointAt(i);
            int size = cp < 128 ? 1 : cp < 2048 ? 2 : cp < 65536 ? 3 : 4;
            if (bytes + size > 75) {
                out.write("\r\n ");
                bytes = 1;
            }
            out.write(text, i, Character.charCount(cp));
            i += Character.charCount(cp);
            bytes += size;
        }
        out.write("\r\n");
    }
}

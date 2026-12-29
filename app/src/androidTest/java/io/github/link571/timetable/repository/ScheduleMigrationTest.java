package io.github.link571.timetable.repository;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.util.*;
import org.junit.Test;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import static org.junit.Assert.*;

public class ScheduleMigrationTest {
    private static void createV2(android.database.sqlite.SQLiteDatabase legacy) throws Exception {
        var assets = InstrumentationRegistry.getInstrumentation().getContext().getAssets();
        StringBuilder json = new StringBuilder();
        try (var reader = new BufferedReader(new InputStreamReader(
                assets.open("room-v2.json"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) json.append(line);
        }
        JSONObject schema = new JSONObject(json.toString()).getJSONObject("database");
        assertEquals(2, schema.getInt("version"));
        JSONArray tables = schema.getJSONArray("entities");
        for (int i = 0; i < tables.length(); i++) {
            JSONObject table = tables.getJSONObject(i);
            String name = table.getString("tableName");
            legacy.execSQL(table.getString("createSql").replace("${TABLE_NAME}", name));
            JSONArray indices = table.optJSONArray("indices");
            for (int j = 0; indices != null && j < indices.length(); j++) {
                legacy.execSQL(indices.getJSONObject(j).getString("createSql").replace("${TABLE_NAME}", name));
            }
        }
        legacy.setVersion(2);
    }

    @Test public void upgradesV2WithoutMixingTermsOrOverwritingRulesOnEdit() throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "migration-" + java.util.UUID.randomUUID();
        Context isolated = new ContextWrapper(app) {
            @Override public SharedPreferences getSharedPreferences(String key, int mode) {
                return super.getSharedPreferences(name + key, mode);
            }
        };
        String[] times = PreferenceUtils.DEFAULT_PERIOD_TIMES.clone();
        times[0] = "07:45-08:30";
        String rule = "20260912-20260912-补课";
        isolated.getSharedPreferences("timetable_prefs",0).edit().putInt("schedule_semester",1)
                .putString("schedule_profile_2",PreferenceUtils.snapshot(new int[]{5,5,2},times)).commit();
        isolated.getSharedPreferences("special_days_2",0).edit().putInt(rule,20260907).commit();
        try (var legacy = app.openOrCreateDatabase(name,0,null)) {
            createV2(legacy);
            legacy.execSQL("INSERT INTO semester VALUES(1,'A',1788739200000,18,1,1),(2,'B',1788739200000,18,1,0)");
            legacy.execSQL("INSERT INTO course (id, name, classroom, dayOfWeek, startPeriod, duration, "
                    + "weekPattern, color, semesterId, notes) VALUES(42,'高数','A203',1,1,2,'1,3,5',0,2,'单周')");
        }
        AppDatabase db = Room.databaseBuilder(app,AppDatabase.class,name)
                .addMigrations(AppDatabase.migrateSchedules(isolated)).build();
        try {
            var dao = db.semesterDao();
            assertEquals("08:00-08:45",PreferenceUtils.timesFor(app,dao.getActiveSemesterSync())[0]);
            var second = dao.getByIdSync(2);
            second.scheduleJson = null;
            second.specialDaysJson = null;
            second.setName("Renamed");
            dao.update(second);
            dao.deactivateAll();
            dao.activate(2);
            var restored = dao.getActiveSemesterSync();
            assertArrayEquals(times,PreferenceUtils.timesFor(app,restored));
            var courses = db.courseDao().getCoursesBySemesterSync(2);
            assertEquals(1, courses.size());
            assertEquals(42, courses.get(0).getId());
            assertEquals("单周", courses.get(0).getNotes());
            assertEquals(Arrays.asList(1,3,5), courses.get(0).getWeekPattern());
            assertTrue(db.courseDao().getCoursesBySemesterSync(1).isEmpty());
            assertEquals(20260907,SpecialDays.rules(restored).get(rule).intValue());
            assertTrue(SpecialDays.rules(dao.getByIdSync(1)).isEmpty());
        } finally {
            db.close();
            app.deleteDatabase(name);
            app.deleteSharedPreferences(name+"timetable_prefs");
            app.deleteSharedPreferences(name+"special_days_2");
        }
    }
}

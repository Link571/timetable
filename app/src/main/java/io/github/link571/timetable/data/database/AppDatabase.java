package io.github.link571.timetable.data.database;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import io.github.link571.timetable.data.converter.Converters;
import io.github.link571.timetable.data.dao.CourseDao;
import io.github.link571.timetable.data.dao.SemesterDao;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.data.model.Semester;

@Database(entities = {Course.class, Semester.class}, version = 3, exportSchema = true)
@TypeConverters({Converters.class})
public abstract class AppDatabase extends RoomDatabase {

    private static volatile AppDatabase INSTANCE;

    public abstract CourseDao courseDao();
    public abstract SemesterDao semesterDao();

    /**
     * v1 → v2 迁移：预留迁移模板（当前无结构变更）
     * 后续版本变更时，在此处添加新的 Migration 子类并递增 version
     */
    private static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            // 当前版本无表结构变更，仅为演示迁移模式
            // 实际需要变更时，在此执行 SQL：
            // database.execSQL("ALTER TABLE course ADD COLUMN xxx TEXT");
        }
    };

    public static Migration migrateSchedules(Context context) {
        return new Migration(2, 3) {
            @Override public void migrate(SupportSQLiteDatabase db) {
                db.execSQL("ALTER TABLE semester ADD COLUMN scheduleJson TEXT");
                db.execSQL("ALTER TABLE semester ADD COLUMN specialDaysJson TEXT");
                try (android.database.Cursor rows = db.query("SELECT id FROM semester")) {
                    while (rows.moveToNext()) {
                        int id = rows.getInt(0);
                        String schedule = io.github.link571.timetable.util.PreferenceUtils.legacyProfile(context, id);
                        String rules = new org.json.JSONObject(context.getSharedPreferences(
                                "special_days_" + id, Context.MODE_PRIVATE).getAll()).toString();
                        db.execSQL("UPDATE semester SET scheduleJson=?, specialDaysJson=? WHERE id=?",
                                new Object[]{schedule, rules, id});
                    }
                }
            }
        };
    }

    public static AppDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    RoomDatabase.Builder<AppDatabase> builder = Room.databaseBuilder(
                        context.getApplicationContext(),
                        AppDatabase.class,
                        "timetable.db"
                    );
                    INSTANCE = builder.addMigrations(MIGRATION_1_2, migrateSchedules(context.getApplicationContext())).build();
                }
            }
        }
        return INSTANCE;
    }
}

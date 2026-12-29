package io.github.link571.timetable.repository;

import android.content.Context;
import android.net.Uri;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.util.PreferenceUtils;
import org.json.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** A separate envelope for multiple schedules. References are file-local, not Room IDs. */
public final class FullBackup {
    private static final int LIMIT = 8 * 1024 * 1024;
    private final Context context;
    private final SemesterArchive archive;

    public FullBackup(Context context) {
        this.context = context.getApplicationContext();
        archive = new SemesterArchive(context);
    }

    public void exportTo(Uri file, boolean preferences) throws IOException, JSONException {
        List<Semester> terms = AppDatabase.getInstance(context).semesterDao().getAllSemestersSync();
        if (terms.isEmpty()) throw new IllegalStateException("请先创建学期");
        JSONArray rows = new JSONArray();
        int active = 0, size = 0;
        for (Semester term : terms) {
            int ref = rows.length() + 1;
            if (term.isActive()) active = ref;
            JSONObject item = archive.snapshot(term).put("ref", ref);
            size += SemesterArchive.serialize(item, SemesterArchive.LIMIT).length;
            if (size > LIMIT) throw new IllegalArgumentException("备份超过 8 MiB，请分学期导出");
            rows.put(item);
        }
        JSONObject root = new JSONObject().put("backupVersion", 1)
                .put("active", active).put("semesters",rows);
        if (preferences) root.put("preferences",new JSONObject()
                .put("leadMinutes",PreferenceUtils.getReminderMinutes(context))
                .put("weekMode",PreferenceUtils.getWeekMode(context))
                .put("offWeek",PreferenceUtils.showOffWeek(context)));
        byte[] bytes = SemesterArchive.serialize(root,LIMIT);
        parse(new JSONObject(new String(bytes, StandardCharsets.UTF_8)));
        archive.write(file,bytes);
    }

    public static final class Plan {
        public final List<SemesterArchive.Preview> terms = new ArrayList<>();
        public int activeIndex = -1;
        public int leadMinutes, weekMode;
        public boolean offWeek;
        public int warnings;
        public final List<String> details = new ArrayList<>();

        public SemesterArchive.Preview active() { return terms.get(activeIndex); }
    }

    public Plan read(Uri file) throws IOException, JSONException {
        return parse(archive.read(file,LIMIT));
    }

    static Plan parse(JSONObject root) throws JSONException {
        if (SemesterArchive.integer(root.get("backupVersion")) != 1) throw new JSONException("backup version");
        int active = SemesterArchive.integer(root.get("active"));
        JSONArray rows = root.getJSONArray("semesters");
        Plan plan = new Plan();
        Set<Integer> references = new HashSet<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject item = rows.getJSONObject(i);
            int ref = SemesterArchive.integer(item.get("ref"));
            if (ref < 1 || !references.add(ref)) throw new JSONException("duplicate reference");
            if (ref == active) plan.activeIndex = i;
            SemesterArchive.Preview draft = SemesterArchive.parse(item, "");
            if (draft.times == null || !draft.hasRules || draft.legacy) throw new JSONException("incomplete backup");
            plan.terms.add(draft);
            ArchiveReview check = ArchiveReview.check(draft.courses, draft.term.getTotalWeeks(), draft.times.length);
            plan.details.add((ref == active ? "当前 · " : "") + draft.term.getName()
                    + " · " + draft.courses.size() + " 条课程 · 每天 " + draft.times.length
                    + " 节 · 特殊日期 " + draft.rules.size() + " 条");
            plan.warnings += check.issues.size();
            for (ArchiveReview.Issue issue : check.issues) plan.details.add(issue.toString());
        }
        if (plan.activeIndex < 0) throw new JSONException("no active semester");
        if (root.has("preferences")) {
            JSONObject prefs = root.getJSONObject("preferences");
            plan.leadMinutes = SemesterArchive.integer(prefs.get("leadMinutes"));
            plan.weekMode = SemesterArchive.integer(prefs.get("weekMode"));
            plan.offWeek = prefs.getBoolean("offWeek");
            if (plan.leadMinutes < 5 || plan.leadMinutes > 60 || plan.leadMinutes % 5 != 0
                    || plan.weekMode < 0 || plan.weekMode > PreferenceUtils.WEEK_MODE_SMART) throw new JSONException("preferences");
        }
        return plan;
    }

    public int restore(Plan plan, boolean preferences, boolean confirmed) {
        if (plan.warnings > 0 && !confirmed) throw new IllegalStateException("请先核对课程");
        int id = archive.restoreAll(plan.terms, plan.activeIndex);
        if (preferences && plan.leadMinutes > 0) {
            PreferenceUtils.setReminderMinutes(context,plan.leadMinutes);
            PreferenceUtils.setWeekMode(context,plan.weekMode);
            PreferenceUtils.setShowOffWeek(context,plan.offWeek);
        }
        return id;
    }
}

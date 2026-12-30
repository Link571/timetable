package io.github.link571.timetable.ui.settings;

import io.github.link571.timetable.R;

import android.app.DatePickerDialog;
import android.content.Context;
import android.widget.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.repository.TimetableRepository;
import io.github.link571.timetable.util.DateUtils;
import io.github.link571.timetable.util.SpecialDays;
import java.util.*;

final class SpecialDayDialog {
    private final Context context;
    private final Map<String,Integer> rules;
    private final int termId;
    private final Calendar min, max;

    SpecialDayDialog(Context context, Semester term) {
        this.context = context;
        rules = SpecialDays.rules(term);
        termId = term.getId();
        min = DateUtils.getDateForDay(term.getStartDate(),1,1);
        max = DateUtils.getDateForDay(term.getStartDate(),term.getTotalWeeks(),7);
    }

    private String format(int key) {
        return String.format(Locale.ROOT,"%04d-%02d-%02d",key/10000,key/100%100,key%100);
    }

    void show() {
        List<String> keys = new ArrayList<>(rules.keySet());
        Collections.sort(keys);
        List<String> labels = new ArrayList<>();
        labels.add("＋  停课或连续放假");
        labels.add("＋  指定日期补课");
        for (String key : keys) {
            String[] parts = key.split("-",3);
            String span = format(Integer.parseInt(parts[0]));
            if (!parts[0].equals(parts[1])) span += " 至 " + format(Integer.parseInt(parts[1]));
            int from = rules.get(key);
            String warning = "";
            if (from != 0 && (from < SpecialDays.key(min) || from > SpecialDays.key(max)))
                warning = "（来源超出学期，未生效）";
            else if (Integer.parseInt(parts[0]) < SpecialDays.key(min) || Integer.parseInt(parts[1]) > SpecialDays.key(max))
                warning = "（超出学期的日期不生效）";
            labels.add(parts[2] + " · " + span + (from == 0 ? " 停课" : " 按 " + format(from) + " 上课") + warning);
        }
        new MaterialAlertDialogBuilder(context).setTitle("特殊日期安排")
                .setItems(labels.toArray(new String[0]), (d,i) -> {
                    if (i < 2) add(i == 1);
                    else new MaterialAlertDialogBuilder(context).setTitle("删除安排并恢复原课表？")
                            .setMessage(labels.get(i))
                            .setPositiveButton("删除",(a,b) -> { rules.remove(keys.get(i-2)); apply(); })
                            .setNegativeButton("返回",(a,b) -> show()).show();
                }).setNegativeButton("关闭",null).show();
    }

    private void apply() {
        TimetableRepository.getInstance(context).saveSpecialDays(termId, new org.json.JSONObject(rules).toString());
        show();
    }

    private void add(boolean makeup) {
        Calendar first = Calendar.getInstance();
        first.setTimeInMillis(Math.max(min.getTimeInMillis(), Math.min(max.getTimeInMillis(), DateUtils.getTodayStart())));
        Calendar second = (Calendar)first.clone();
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(24*context.getResources().getDisplayMetrics().density);
        box.setPadding(pad,0,pad,0);
        EditText name = new EditText(context);
        name.setHint("安排名称（选填）");
        name.setSingleLine();
        box.addView(name);
        Button start = new Button(context), end = new Button(context);
        box.addView(start);
        box.addView(end);
        Runnable update = () -> {
            start.setText(context.getString(R.string.special_date_value,makeup ? "补课日期" : "开始日期",format(SpecialDays.key(first))));
            end.setText(context.getString(R.string.special_date_value,makeup ? "按哪天上课" : "结束日期",format(SpecialDays.key(second))));
        };
        update.run();
        start.setOnClickListener(v -> pick(first, () -> {
            if (!makeup && second.before(first)) second.setTimeInMillis(first.getTimeInMillis());
            update.run();
        }));
        end.setOnClickListener(v -> pick(second,update));
        TextView note = new TextView(context);
        note.setText(makeup ? "替换补课当天的全部课程，采用来源日期原有的课程和周次。来源日期不变。" : "包含开始和结束当天。停课期间不发送课程提醒。");
        box.addView(note);
        var dialog = new MaterialAlertDialogBuilder(context).setTitle(makeup ? "补课" : "停课")
                .setView(box).setNegativeButton("取消",null).setPositiveButton("保存",null).show();
        dialog.getButton(-1).setOnClickListener(v -> {
            int a = SpecialDays.key(first), b = SpecialDays.key(second);
            if (makeup ? a == b : b < a) {
                note.setText(makeup ? "请选择不同的来源日期" : "结束日期不能早于开始日期");
                return;
            }
            int last = makeup ? a : b;
            for (String key : rules.keySet()) {
                String[] parts = key.split("-",3);
                if (Integer.parseInt(parts[0]) <= last && Integer.parseInt(parts[1]) >= a) {
                    note.setText("与已有安排重叠，请先删除原安排或选择其他日期。");
                    return;
                }
            }
            String title = name.getText().toString().trim();
            if (title.isEmpty()) title = makeup ? "补课" : "放假";
            dialog.dismiss();
            rules.put(a+"-"+last+"-"+title, makeup ? b : 0);
            apply();
        });
    }

    private void pick(Calendar date, Runnable update) {
        DatePickerDialog picker = new DatePickerDialog(context,(v,y,m,d) -> {
            date.set(y,m,d);
            update.run();
        },date.get(Calendar.YEAR),date.get(Calendar.MONTH),date.get(Calendar.DATE));
        picker.getDatePicker().setMinDate(min.getTimeInMillis());
        picker.getDatePicker().setMaxDate(max.getTimeInMillis());
        picker.show();
    }
}

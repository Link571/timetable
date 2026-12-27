package io.github.link571.timetable.ui.course;

import io.github.link571.timetable.R;

import android.content.Context;
import android.widget.*;
import androidx.core.util.Consumer;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import io.github.link571.timetable.data.model.Course;
import io.github.link571.timetable.util.PreferenceUtils;
import io.github.link571.timetable.util.WeekPatternUtils;
import java.util.*;

final class SlotDialog {
    static void show(Context context, Course slot, int weeks, boolean editing, Consumer<Course> done) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20*context.getResources().getDisplayMetrics().density);
        box.setPadding(pad,0,pad,0);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(box);
        Button day = new Button(context), start = new Button(context), end = new Button(context);
        Button pattern = new Button(context);
        EditText room = new EditText(context);
        room.setHint("上课地点");
        room.setText(slot.getClassroom());
        room.setSingleLine();
        box.addView(room);
        box.addView(day);
        box.addView(start);
        box.addView(end);
        box.addView(pattern);
        TextView message = new TextView(context);
        message.setText("保存课程后，各时段可分别编辑。");
        box.addView(message);
        Runnable update = () -> {
            int first = slot.getStartPeriod(), last = first+slot.getDuration()-1;
            day.setText(WeekPatternUtils.getDayName(slot.getDayOfWeek()));
            start.setText(context.getString(R.string.slot_clock,"开始",first,WeekPatternUtils.getPeriodTime(context,first)));
            end.setText(context.getString(R.string.slot_clock,"结束",last,WeekPatternUtils.getPeriodTime(context,last)));
            pattern.setText(context.getString(R.string.slot_weeks,WeekPatternUtils.formatForDisplay(slot.getWeekPattern(),weeks)));
        };
        update.run();
        String[] days = new String[7];
        for(int i=0;i<7;i++) days[i]=WeekPatternUtils.getDayName(i+1);
        day.setOnClickListener(v -> new MaterialAlertDialogBuilder(context).setItems(days,(d,i)->{
            slot.setDayOfWeek(i+1);
            update.run();
        }).show());
        int total = PreferenceUtils.getTotalPeriodCount(context);
        for (Button button : new Button[]{start,end}) button.setOnClickListener(v -> {
            int base = button == start ? 1 : slot.getStartPeriod();
            String[] labels = new String[button == start ? total : Math.min(4,total-base+1)];
            for(int i=0;i<labels.length;i++)
                labels[i]="第"+(base+i)+"节  "+WeekPatternUtils.getPeriodTime(context,base+i);
            new MaterialAlertDialogBuilder(context).setItems(labels,(d,i)->{
                if(button == start) {
                    slot.setStartPeriod(i+1);
                    slot.setDuration(Math.min(slot.getDuration(),total-i));
                } else slot.setDuration(i+1);
                update.run();
            }).show();
        });
        pattern.setOnClickListener(v -> {
            String[] names = new String[weeks];
            boolean[] checked = new boolean[weeks];
            for(int i=0;i<weeks;i++){
                names[i]="第"+(i+1)+"周";
                checked[i]=slot.getWeekPattern().contains(i+1);
            }
            new MaterialAlertDialogBuilder(context).setTitle("选择上课周次")
                    .setMultiChoiceItems(names,checked,(d,i,on)->checked[i]=on)
                    .setPositiveButton("确定",(d,i)->{
                        List<Integer> selected = new ArrayList<>();
                        for(int n=0;n<weeks;n++) if(checked[n]) selected.add(n+1);
                        slot.setWeekPattern(selected);
                        update.run();
                    }).setNegativeButton("取消",null).show();
        });
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context)
                .setTitle(editing ? "编辑上课时间" : "添加上课时间")
                .setView(scroll).setNegativeButton("取消",null).setPositiveButton("确定",null);
        if(editing) builder.setNeutralButton("移除",(d,i)->done.accept(null));
        var dialog = builder.show();
        dialog.getButton(-1).setOnClickListener(v -> {
            slot.setClassroom(room.getText().toString().trim());
            if(slot.getClassroom().isEmpty()) room.setError("请输入上课地点");
            else if(slot.getWeekPattern().isEmpty()) message.setText("请选择至少一周");
            else {
                done.accept(slot);
                dialog.dismiss();
            }
        });
    }
}

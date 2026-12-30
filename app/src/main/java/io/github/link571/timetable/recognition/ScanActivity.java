package io.github.link571.timetable.recognition;

import android.app.DatePickerDialog;
import android.content.*;
import android.graphics.*;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia;
import androidx.appcompat.app.*;
import androidx.core.view.*;
import androidx.lifecycle.ViewModelProvider;
import io.github.link571.timetable.R;
import io.github.link571.timetable.data.model.*;
import io.github.link571.timetable.util.*;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.*;
import static io.github.link571.timetable.recognition.ScanModel.Step.*;

public final class ScanActivity extends AppCompatActivity {
    private ScanModel model;
    private LinearLayout root, body;
    private ScrollView scroll;
    private int accent;
    private final ActivityResultLauncher<PickVisualMediaRequest> picker =
            registerForActivityResult(new PickVisualMedia(), uri -> {
                if(uri!=null) model.load(uri);
            });

    public static void open(Context context) {
        context.startActivity(new Intent(context,ScanActivity.class));
    }

    @Override protected void onCreate(Bundle saved) {
        int mode=PreferenceUtils.appearance(this,PreferenceUtils.MODE);
        getDelegate().setLocalNightMode(mode==1?AppCompatDelegate.MODE_NIGHT_YES:
                mode==2?AppCompatDelegate.MODE_NIGHT_NO:AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        super.onCreate(saved);
        model=new ViewModelProvider(this).get(ScanModel.class);
        accent=getColor(R.color.blue_primary);
        root=stack();
        root.setBackgroundColor(getColor(R.color.settings_bg));
        setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets)->{
            androidx.core.graphics.Insets i=insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    |WindowInsetsCompat.Type.displayCutout()|WindowInsetsCompat.Type.ime());
            int pad=Math.max(dp(16),(getResources().getDisplayMetrics().widthPixels-dp(760))/2);
            v.setPadding(i.left+pad,i.top,i.right+pad,i.bottom+dp(8));
            return insets;
        });
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { back(); }
        });
        model.status.observe(this,this::render);
    }

    private void back() {
        if(model.saving) return;
        if(!model.status.getValue().isEmpty()) { model.cancel(); return; }
        switch(model.step) {
            case CROP: model.go(PICK); break;
            case GRID: model.go(CROP); break;
            case REVIEW:
                new MaterialAlertDialogBuilder(this).setTitle("返回调整网格？")
                        .setMessage("重新生成课程会丢弃本次校对。原有课表不会改变。")
                        .setNegativeButton("继续校对",null).setPositiveButton("返回",(d,i)->model.go(GRID)).show();
                break;
            case TARGET: model.go(REVIEW); break;
            case DIFF: model.go(TARGET); break;
            case CONFIRM: model.go(model.choice!=0 && model.update ? DIFF : TARGET); break;
            default: finish();
        }
    }

    private int dp(int n) {return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout stack() {
        LinearLayout v=new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); return v;
    }
    private LinearLayout row(LinearLayout parent) {
        LinearLayout v=new LinearLayout(this); v.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(v,-1,-2); return v;
    }
    private void add(LinearLayout parent,View child) {
        if(parent.getOrientation()==LinearLayout.VERTICAL) parent.addView(child,-1,-2);
        else parent.addView(child,new LinearLayout.LayoutParams(0,-2,1));
    }
    private TextView label(LinearLayout parent,String text,int size) {
        TextView v=new TextView(this);
        v.setText(text); v.setTextSize(size); v.setPadding(dp(4),dp(6),dp(4),dp(6));
        v.setTextColor(getColor(size<=14?R.color.text_secondary:R.color.text_primary));
        if(size>=17) v.setTypeface(Typeface.DEFAULT_BOLD);
        add(parent,v);
        return v;
    }
    private TextView link(LinearLayout parent,String title,Runnable action) {
        TextView v=label(parent,title,15);
        v.setGravity(Gravity.CENTER); v.setMinHeight(dp(48)); v.setTextColor(accent);
        v.setOnClickListener(b->action.run()); v.setBackgroundResource(R.drawable.course_pill);
        return v;
    }
    private void primary(String title,Runnable action) {
        MaterialButton b=new MaterialButton(this);
        b.setText(title); b.setMinHeight(dp(54)); b.setOnClickListener(v->action.run());
        root.addView(b,-1,-2);
    }
    private LinearLayout card() {
        LinearLayout v=stack();
        v.setBackgroundResource(R.drawable.course_surface);
        v.setPadding(dp(12),dp(10),dp(12),dp(10));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.bottomMargin=dp(10); body.addView(v,params);
        return v;
    }
    private EditText field(LinearLayout p,String title,String value,boolean number) {
        LinearLayout box=stack(); add(p,box); label(box,title,13);
        EditText e=new EditText(this); e.setSingleLine(); e.setTextSize(16);
        e.setInputType(number?InputType.TYPE_CLASS_NUMBER:InputType.TYPE_CLASS_TEXT);
        e.setText(value); e.setMinHeight(dp(48)); box.addView(e,-1,-2);
        return e;
    }
    private int number(EditText e) {
        try {return Integer.parseInt(e.getText().toString());} catch(NumberFormatException ex) {return 0;}
    }
    private void toast(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }

    private void render(String busy) {
        root.removeAllViews();
        if(!model.message.isEmpty()) { toast(model.message); model.message=""; }
        if(!busy.isEmpty()) {
            LinearLayout progress=stack(); progress.setGravity(Gravity.CENTER);
            progress.addView(new ProgressBar(this),dp(52),dp(52));
            label(progress,busy,17).setGravity(Gravity.CENTER);
            root.addView(progress,new LinearLayout.LayoutParams(-1,0,1));
            if(!model.saving) link(root,"取消",model::cancel);
            return;
        }
        String[] titles={"截图智能识别","裁剪截图","校准网格","核对课程","选择学期","对照新旧课表","确认导入","导入完成"};
        LinearLayout bar=row(root);
        TextView back=new TextView(this);
        back.setText("‹"); back.setTextSize(32); back.setGravity(Gravity.CENTER);
        back.setContentDescription("返回"); back.setOnClickListener(v->back());
        bar.addView(back,dp(44),dp(52));
        label(bar,titles[model.step.ordinal()],21);
        if(model.step==REVIEW) {
            TextView source=new TextView(this); source.setText("查看原图"); source.setTextColor(accent);
            source.setGravity(Gravity.CENTER); source.setOnClickListener(v->source());
            bar.addView(source,dp(80),dp(48));
        }
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(titles.length); progress.setProgress(model.step.ordinal()+1);
        root.addView(progress,-1,dp(8));
        if(model.step==CROP || model.step==GRID) {adjust();return;}
        scroll=new ScrollView(this);
        body=stack(); body.setPadding(0,dp(12),0,dp(12));
        scroll.addView(body,-1,-2); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        switch(model.step) {
            case PICK:
                LinearLayout info=card();
                ImageView icon=new ImageView(this);
                icon.setImageResource(R.drawable.ic_scan_table);
                info.addView(icon,dp(54),dp(54));
                label(info,"从一张截图生成课表",21);
                label(info,"保留顶部的星期、左侧节次和完整课程卡片。支持五天、七天课表及周日首列。",16);
                label(info,"图片只在本机处理，无需联网。确认导入前不会改动课表。",14);
                label(body,"如何核对",17);
                label(body,"1   裁剪无关内容，把蓝线对齐课程格。\n\n2   核对课程名、教室和节次，补全缺失的周次。\n\n3   新建学期、追加课程或对照更新旧课表，重复课程会跳过。",15);
                primary("选择课表截图",()->picker.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(PickVisualMedia.ImageOnly.INSTANCE).build()));
                break;
            case REVIEW: review(); break;
            case TARGET: targets(); break;
            case DIFF: compareRows(); break;
            case CONFIRM: confirm(); break;
            case DONE:
                label(card(),model.plan.summary(),18);
                label(body,"已切换至「"+model.target.getName()+"」。请核对课表及作息时间。",16);
                label(body,"仅在离开本页前可撤销本次导入。",14);
                link(body,"撤销本次导入",()->new MaterialAlertDialogBuilder(this)
                        .setTitle("撤销本次导入？")
                        .setMessage(model.choice==0 ? "将移除本次创建的学期并恢复原学期。" : "将恢复原有时段并移除本次新增的课程。")
                        .setNegativeButton("取消",null).setPositiveButton("撤销",(d,i)->model.undo()).show());
                primary("完成",this::finish);
                break;
            default: break;
        }
    }

    private void adjust() {
        boolean crop=model.step==CROP;
        Grid g=crop?model.crop:model.grid;
        label(root,crop?"拖动边框裁剪，保留星期和节次。双指可缩放。":
                (g.inferred?"未完整识别表头，请手动校准。":"")+"拖动蓝线对齐课程格，排除表头和节次栏。",14);
        root.addView(new GridOverlay(this,crop?model.original:model.image,g),new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout tools=row(root);
        if(crop) {
            link(tools,"旋转 90°",model::rotate);
            link(tools,"自动裁剪",model::autoCrop);
            link(tools,"重置裁剪",()->model.reset(model.original));
            primary("开始识别",model::recognize);
        } else {
            link(tools,(g.sundayFirst?"周日起":"周一起")+" · "+(g.cols.length-1)+" 天\n"+(g.rows.length-1)+" 行 × "+g.stride+" 节 ▾",this::dimensions);
            link(tools,"自动校准",model::detect);
            primary("生成课程预览",model::parse);
        }
    }

    private void dimensions() {
        Grid g=model.grid;
        LinearLayout box=stack();
        EditText days=field(box,"星期列数（5 或 7）",""+(g.cols.length-1),true);
        EditText periods=field(box,"课程行数（不含表头）",""+(g.rows.length-1),true);
        CheckBox sunday=new CheckBox(this); sunday.setText(R.string.scan_sunday);
        sunday.setChecked(g.sundayFirst); box.addView(sunday);
        CheckBox pair=new CheckBox(this); pair.setText(R.string.scan_pair);
        pair.setChecked(g.stride==2); box.addView(pair);
        dialog("课表结构",box,()->{
            int d=number(days),n=number(periods);
            if((d!=5 && d!=7) || n<1 || n>(pair.isChecked()?15:30) || g.rows[g.rows.length-1]-g.rows[0]<n*3) {
                toast("请检查列数、节数及蓝框高度");return false;
            }
            g.sundayFirst=sunday.isChecked(); g.stride=pair.isChecked()?2:1;
            if(g.stride==2) g.cells=true;
            if(d!=g.cols.length-1) g.cols=Grid.edges(g.cols[0],g.cols[g.cols.length-1],d);
            if(n!=g.rows.length-1) g.rows=Grid.edges(g.rows[0],g.rows[g.rows.length-1],n);
            g.inferred=true; model.go(GRID); return true;
        });
    }

    private void source() {
        ImageView v=new ImageView(this); v.setImageBitmap(model.image); v.setAdjustViewBounds(true);
        ScrollView container=new ScrollView(this);container.addView(v,-1,-2);
        new MaterialAlertDialogBuilder(this).setView(container).setPositiveButton("关闭",null).show();
    }

    private void dialog(String title,LinearLayout content,java.util.function.BooleanSupplier accept) {
        ScrollView container=new ScrollView(this);
        content.setPadding(dp(20),dp(8),dp(20),dp(8));
        container.addView(content);
        AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle(title).setView(container)
                .setNegativeButton("取消",null).setPositiveButton("确定",null).create();
        dialog.show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{if(accept.getAsBoolean())dialog.dismiss();});
    }

    private void refresh() {
        int offset=scroll.getScrollY();
        model.go(REVIEW);
        ScrollView target=scroll;
        target.post(()->target.scrollTo(0,offset));
    }

    private String issue(Draft d) {
        String problem=d.problem(52,30);
        if(!problem.isEmpty()) return problem;
        String fields=RecognitionHints.disputes(d);
        if(!d.checked && !fields.isEmpty()) return "请核对"+fields+"，可点选候选值";
        return !d.checked && d.uncertain?"请核对推断字段":"";
    }

    private void review() {
        int count=0,warnings=0;
        for(Draft d:model.drafts) if(d.selected){count++;if(!issue(d).isEmpty())warnings++;}
        label(body,"已选 "+count+" / "+model.drafts.size()+" 条   ·   待核对 "+warnings+" 条",17);
        label(body,"识别文字和节次可能有误。若截图仅展示某一周，请指定该周，不要直接选每周。",14);
        LinearLayout tools=row(body);
        link(tools,model.preview?"课程列表":"课表预览",()->{model.preview=!model.preview;model.go(REVIEW);});
        link(tools,"批量周次",this::batch);
        link(tools,"补录课程",()->edit(new Draft()));
        LinearLayout options=row(body);
        link(options,model.filter?"显示全部":"仅待核对",()->{model.filter=!model.filter;model.go(REVIEW);});
        boolean select=count!=model.drafts.size();
        link(options,select?"全选":"取消全选",()->{
            for(Draft d:model.drafts)d.selected=select;
            refresh();
        });
        if(model.drafts.isEmpty()) label(body,"没有找到课程。可返回调整网格、换图或手动添加。",16);
        if(model.filter && model.drafts.stream().noneMatch(d->!issue(d).isEmpty()))
            label(body,"已核对完毕，点「显示全部」可再次检查。",15);
        if(model.preview) timetable();
        else for(Draft d:model.drafts) {
            if(model.filter && issue(d).isEmpty())continue;
            LinearLayout box=card(), head=row(box);
            CheckBox check=new CheckBox(this); check.setChecked(d.selected);
            check.setContentDescription("选择"+d.name); head.addView(check,dp(44),dp(48));
            check.setOnCheckedChangeListener((v,yes)->{d.selected=yes;refresh();});
            label(head,d.name.isEmpty()?"未识别名称":d.name,17);
            TextView edit=label(head,"编辑  ›",14);
            edit.setLayoutParams(new LinearLayout.LayoutParams(dp(68),-2));
            edit.setTextColor(accent);
            label(box,slot(d)+"    "+d.room+"  "+d.teacher,15);
            String warning=issue(d);
            label(box,(d.weeks.isEmpty()?"":d.weeks+"  ")+(warning.isEmpty()?(d.checked?"已确认":"请对照原图"):warning),14)
                    .setTextColor(warning.isEmpty()?accent:getColor(R.color.text_primary));
            box.setOnClickListener(v->edit(d));
        }
        primary("下一步 · 选择学期",()->{
            boolean any=false;
            for(Draft d:model.drafts) if(d.selected){
                any=true;
                String problem=d.problem(52,30);
                if(!problem.isEmpty()){toast(problem);edit(d);return;}
            }
            if(!any) toast("请至少选择一条课程"); else model.targets();
        });
    }

    private String slot(Draft d) {
        return WeekPatternUtils.getDayName(d.day)+" 第"+d.start+(d.duration>1?"–"+(d.start+d.duration-1):"")+"节";
    }

    private void timetable() {
        HorizontalScrollView pane=new HorizontalScrollView(this);
        body.addView(pane,-1,-2);
        LinearLayout table=stack();pane.addView(table);
        int days=model.grid.cols.length-1,periods=(model.grid.rows.length-1)*model.grid.stride;
        for(Draft d:model.drafts) { days=Math.max(days,d.day); periods=Math.max(periods,Math.min(30,d.start+d.duration-1)); }
        for(int period=0;period<=periods;period++) {
            LinearLayout line=row(table);
            TextView n=new TextView(this);n.setText(period==0?"节":String.valueOf(period)); n.setGravity(Gravity.CENTER);
            line.addView(n,dp(30),dp(44));
            for(int day=1;day<=days;day++) {
                LinearLayout cell=stack();line.addView(cell,dp(96),-2);
                if(period==0) label(cell,WeekPatternUtils.getDayName(day),14);
                else for(Draft d:model.drafts) if(d.day==day && d.start==period && (!model.filter || !issue(d).isEmpty())) {
                    TextView v=link(cell,(d.selected?"":"未选 ")+d.name+"\n"+slot(d),()->edit(d));
                    v.setTextSize(12);
                }
            }
        }
    }

    private void batch() {
        LinearLayout box=stack();
        EditText weeks=field(box,"周次，例如 3、1-16单周、每周、1-8,10-16","",false);
        CheckBox missing=new CheckBox(this); missing.setText("只补充已选课程中缺失的周次"); missing.setChecked(true);
        box.addView(missing);
        dialog("批量设置周次",box,()->{
            String value=weeks.getText().toString().trim();
            if(Draft.parseWeeks(value,52).isEmpty()){weeks.setError("请填写有效周次");return false;}
            for(Draft d:model.drafts) if(d.selected && (!missing.isChecked() || d.weeks.isEmpty())) d.weeks=value;
            refresh();return true;
        });
    }

    private void candidates(LinearLayout box,EditText field,Set<String> values) {
        if(values.size()<2) return;
        label(box,"点选候选值或手动填写",13);
        HorizontalScrollView choices=new HorizontalScrollView(this);
        LinearLayout options=new LinearLayout(this);
        choices.addView(options);
        box.addView(choices,-1,-2);
        for(String value:values) {
            TextView option=link(options,value.isEmpty()?"留空":value,()->{
                field.setText(value);
                field.setSelection(value.length());
            });
            option.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
            option.setMinWidth(dp(80));
        }
    }

    private void edit(Draft d) {
        LinearLayout box=stack();
        if(d.right>d.left && d.bottom>d.top) {
            ImageView image=new ImageView(this);
            image.setImageBitmap(Bitmap.createBitmap(model.image,d.left,d.top,d.right-d.left,d.bottom-d.top));
            box.addView(image,-1,dp(138));
            label(box,d.raw,14);
        }
        EditText name=field(box,"课程名称",d.name,false);
        candidates(box,name,d.nameOptions);
        EditText room=field(box,"教室或上课地点",d.room,false);
        candidates(box,room,d.roomOptions);
        EditText teacher=field(box,"教师（选填）",d.teacher,false);
        candidates(box,teacher,d.teacherOptions);
        List<Draft> related=RecognitionHints.related(model.drafts,d);
        CheckBox sync=new CheckBox(this);
        if(!related.isEmpty()) {
            sync.setText("同步修改另 "+related.size()+" 条同名课的教师（仅已选、未确认且原姓名相同的记录）");
            box.addView(sync);
        }
        LinearLayout times=row(box);
        EditText day=field(times,"星期 1–7",d.day==0?"":""+d.day,true);
        EditText start=field(times,"起始节",d.start==0?"":""+d.start,true);
        EditText duration=field(times,"连课节数",d.duration==0?"1":""+d.duration,true);
        EditText weeks=field(box,"周次，如 2、每周、1-16双周、1-8,10-16",d.weeks,false);
        dialog("核对课程",box,()->{
            Draft item=new Draft();
            item.name=name.getText().toString().trim();item.room=room.getText().toString().trim();
            item.teacher=teacher.getText().toString().trim(); item.weeks=weeks.getText().toString().trim();
            item.day=number(day);item.start=number(start);item.duration=number(duration);
            String error=item.problem(52,30);
            if(!error.isEmpty()){toast(error);return false;}
            item.raw=d.raw;item.left=d.left;item.right=d.right;item.top=d.top;item.bottom=d.bottom;
            item.checked=true; item.selected=d.selected;
            item.nameOptions.addAll(d.nameOptions);
            item.roomOptions.addAll(d.roomOptions);
            item.teacherOptions.addAll(d.teacherOptions);
            if(sync.isChecked() && !item.teacher.equals(d.teacher)) {
                if(!item.name.equals(d.name)) {toast("课程名已修改，请取消同步教师");return false;}
                for(Draft other:related) {
                    other.teacherOptions.add(other.teacher);
                    other.teacher=item.teacher;
                    other.teacherOptions.add(item.teacher);
                }
            }
            int index=model.drafts.indexOf(d);
            if(index<0)model.drafts.add(item); else model.drafts.set(index,item);
            if(index<0) model.filter=false;
            refresh();return true;
        });
    }

    private void targets() {
        LinearLayout box=card();
        label(box,"导入到",17);
        List<String> names=new ArrayList<>();
        names.add("新建学期");
        for(Semester s:model.semesters) names.add((s.isActive()?"当前 · ":"")+s.getName()+" · "+s.getTotalWeeks()+" 周");
        Spinner spinner=new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));
        spinner.setSelection(model.choice); box.addView(spinner,-1,dp(56));
        LinearLayout form=stack();box.addView(form,-1,-2);
        form.setVisibility(model.choice==0?View.VISIBLE:View.GONE);
        RadioGroup modes=new RadioGroup(this);
        RadioButton append=new RadioButton(this), update=new RadioButton(this);
        append.setId(View.generateViewId()); update.setId(View.generateViewId());
        append.setText("追加课程 · 保留原课表");
        update.setText("更新旧课表 · 逐项对照");
        modes.addView(append); modes.addView(update);
        modes.check(model.update ? update.getId() : append.getId());
        modes.setOnCheckedChangeListener((group,id)->model.update=id==update.getId());
        box.addView(modes);
        modes.setVisibility(model.choice==0 ? View.GONE : View.VISIBLE);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> p,View v,int i,long id) {
                modes.setVisibility(i==0 ? View.GONE : View.VISIBLE);
                model.choice=i;form.setVisibility(i==0?View.VISIBLE:View.GONE);
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        EditText name=field(form,"学期名称",model.name,false);
        EditText weeks=field(form,"教学周数（1–52）",""+model.weeks,true);
        TextWatcher watcher=new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){model.name=name.getText().toString();model.weeks=number(weeks);}
        };
        name.addTextChangedListener(watcher);weeks.addTextChangedListener(watcher);
        label(form,"第一周周一 · 请选择实际开学日期",14);
        TextView date=link(form,DateUtils.formatMondayDate(model.monday),()->{});
        date.setOnClickListener(v->{
            Calendar c=Calendar.getInstance();c.setTimeInMillis(model.monday);
            new DatePickerDialog(this,(picker,y,m,d)->{
                c.set(y,m,d);model.monday=DateUtils.getNearestMonday(c.getTimeInMillis());
                date.setText(DateUtils.formatMondayDate(model.monday));
            },c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH)).show();
        });
        label(body,"新学期沿用当前作息。更新时可选择替换时段，未出现的旧课默认保留。导入成功后会切换到目标学期。",15);
        primary("检查重复与冲突",()->{
            if(model.choice==0 && (model.name.trim().isEmpty() || model.weeks<1 || model.weeks>52)){
                toast("请填写学期名称和 1–52 周的教学周数");return;
            }
            model.prepare();
        });
    }

    private String describe(Course c) {
        return c.getName()+" "+Objects.toString(c.getTeacher(),"")+" · "+c.getClassroom()+"\n"
                +WeekPatternUtils.getDayName(c.getDayOfWeek())+" 第"+c.getStartPeriod()+"–"
                +(c.getStartPeriod()+c.getDuration()-1)+"节 · "
                +WeekPatternUtils.formatForDisplay(c.getWeekPattern(),model.target.getTotalWeeks());
    }

    private void compareRows() {
        ImportReview review=model.review;
        label(body,model.target.getName()+" · 完全一致 "+review.unchanged.size()+" 条",17);
        if (!review.unchanged.isEmpty())
            link(body,"查看一致的课程",()->showRows("完全一致", review.unchanged));
        label(body,"疑似改动默认沿用原课。请核对后选择替换或新增。替换保留原来的备注和颜色。",14);
        for (boolean similar : new boolean[]{true,false}) {
            int count=0;
            for (ImportReview.Change c:review.changes) if (similar!=c.candidates.isEmpty()) count++;
            label(body,(similar?"疑似改动 ":"新增 ")+count+" 条",17);
            for (ImportReview.Change item:review.changes) {
                if (similar==item.candidates.isEmpty()) continue;
                LinearLayout box=card();
                label(box,"截图 · "+describe(item.incoming),16);
                if (similar) label(box,item.original!=null ? "原课 · "+describe(item.original)
                        : item.candidates.size()==1 ? "原课 · "+describe(item.candidates.get(0))
                        : "有 "+item.candidates.size()+" 个相似时段，请手动选择",14);
                link(box,item.skip ? "跳过此条 · 更改选择 ›" : item.original==null ? "作为新增 · 更改选择 ›" : "替换原课 · 更改选择 ›",
                        ()->chooseChange(item));
            }
        }
        List<Course> missing=new ArrayList<>();
        for (Course old:review.unmatched) if (!review.used(old)) missing.add(old);
        label(body,"原有未出现 "+missing.size()+" 条 · 已选移除 "+review.remove.size()+" 条",17);
        if (!missing.isEmpty()) {
            label(body,"部分截图可能缺课。只勾选确认已取消的时段，其他原课保留。",14);
            link(body,"查看原课并选择移除",()->{
                boolean[] checked=new boolean[missing.size()];
                for (int i=0;i<checked.length;i++) checked[i]=review.remove.contains(missing.get(i));
                new MaterialAlertDialogBuilder(this).setTitle("勾选要移除的原课")
                        .setMultiChoiceItems(missing.stream().map(this::describe).toArray(String[]::new),checked,
                                (d,i,on)->checked[i]=on)
                        .setNegativeButton("取消",null).setPositiveButton("确定",(d,i)->{
                            review.remove.clear();
                            for (int j=0;j<checked.length;j++) if (checked[j]) review.remove.add(missing.get(j));
                            redrawComparison();
                        }).show();
            });
        }
        primary("预览变更与冲突",model::previewChanges);
    }

    private void showRows(String title,List<Course> rows) {
        new MaterialAlertDialogBuilder(this).setTitle(title)
                .setItems(rows.stream().map(this::describe).toArray(String[]::new),null)
                .setPositiveButton("关闭",null).show();
    }

    private void chooseChange(ImportReview.Change change) {
        List<Course> available=new ArrayList<>();
        List<String> options=new ArrayList<>(Arrays.asList("跳过此条","作为新增"));
        for (Course old:change.candidates) {
            if (old!=change.original && model.review.used(old)) continue;
            available.add(old);
            options.add("替换 · "+describe(old));
        }
        new MaterialAlertDialogBuilder(this).setTitle(describe(change.incoming))
                .setItems(options.toArray(new String[0]),(d,i)->{
                    model.review.choose(change,i<2 ? null : available.get(i-2),i==0);
                    redrawComparison();
                }).setNegativeButton("取消",null).show();
    }

    private void redrawComparison() {
        int y=scroll.getScrollY();
        render("");
        ScrollView target=scroll;
        target.post(()->target.scrollTo(0,y));
    }

    private void confirm() {
        ImportPlan plan=model.plan;
        LinearLayout box=card();
        label(box,model.target.getName(),19);
        label(box,DateUtils.formatMondayDate(model.target.getStartDate())+" · "+model.target.getTotalWeeks()+" 周",14);
        label(box,plan.summary()+" · 跳过重复 "+plan.duplicates+" 条",16);
        for (Course c : plan.updates) {
            LinearLayout item=card();
            for (Course old : plan.baseline) if (old.getId()==c.getId()) {
                label(item,"原课 · "+describe(old),14);
                break;
            }
            label(item,"改为 · "+describe(c),16);
        }
        if (!plan.removals.isEmpty()) link(body,"查看将移除的 "+plan.removals.size()+" 条原课",
                ()->showRows("将移除的原课",plan.removals));
        if(!plan.conflicts.isEmpty()) {
            label(body,"存在 "+plan.conflicts.size()+" 处时间冲突",17);
            for(String conflict:plan.conflicts)label(body,conflict,15);
            label(body,"返回可修改或取消勾选冲突课程。继续导入会同时保留两门课。",14);
        }
        int weekends = ScheduleRules.weekendCount(plan.additions)+ScheduleRules.weekendCount(plan.updates);
        if (PreferenceUtils.getWeekMode(this) == PreferenceUtils.WEEK_MODE_NORMAL && weekends > 0) {
            CheckBox option = new CheckBox(this);
            option.setText(getString(R.string.weekend_option, weekends));
            option.setChecked(model.expandWeekends);
            option.setOnCheckedChangeListener((v, checked) -> model.expandWeekends = checked);
            body.addView(option);
        }
        for(Course c:plan.additions) {
            LinearLayout item=card();
            label(item,"新增 · "+c.getName()+" · "+c.getClassroom()+" "+c.getTeacher(),16);
            label(item,WeekPatternUtils.getDayName(c.getDayOfWeek())+" 第"+c.getStartPeriod()+"–"+
                    (c.getStartPeriod()+c.getDuration()-1)+"节  "+WeekPatternUtils.formatForDisplay(c.getWeekPattern(),
                    model.target.getTotalWeeks()),14);
        }
        if(plan.changes()==0) primary("没有变更 · 返回核对",this::back);
        else primary("确认导入 · "+plan.changes()+" 条变更",()->{
            if(plan.conflicts.isEmpty() && plan.removals.isEmpty()) model.save();
            else new MaterialAlertDialogBuilder(this).setTitle("确认保存这些变更？")
                    .setMessage(plan.summary()+"。"+(plan.conflicts.isEmpty() ? "" : "重叠的课程会同时保留。"))
                    .setNegativeButton("返回核对",null)
                    .setPositiveButton("确认保存",(d,i)->model.save()).show();
        });
    }
}

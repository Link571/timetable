package io.github.link571.timetable.recognition;

import android.app.Application;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import androidx.lifecycle.*;
import io.github.link571.timetable.data.AppExecutors;
import io.github.link571.timetable.data.database.AppDatabase;
import io.github.link571.timetable.data.model.Semester;
import io.github.link571.timetable.util.*;
import java.util.*;
import java.util.concurrent.*;

public final class ScanModel extends AndroidViewModel {
    enum Step { PICK, CROP, GRID, REVIEW, TARGET, DIFF, CONFIRM, DONE }
    Step step=Step.PICK;
    final MutableLiveData<String> status=new MutableLiveData<>("");
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private Future<?> task;
    private int generation;
    boolean saving, preview, filter;
    String message="";
    Bitmap original, image;
    Grid crop, grid, detectedGrid;
    List<Grid.Word> words;
    List<Draft> drafts=new ArrayList<>();
    List<Semester> semesters=Collections.emptyList();
    boolean expandWeekends;
    Semester target;
    ImportPlan plan;
    ImportReview review;
    ImportBatch batch;
    boolean update;
    int choice, weeks=18;
    String name="新学期";
    long monday=DateUtils.getNearestMonday(System.currentTimeMillis());

    public ScanModel(Application app) { super(app); }

    void go(Step next) {
        step=next;
        status.setValue("");
    }

    void cancel() {
        if(saving) return;
        generation++;
        if(task!=null) task.cancel(true);
        status.setValue("");
    }

    private void run(ExecutorService executor, String label, Callable<Runnable> work) {
        int token=++generation;
        status.setValue(label);
        task=executor.submit(()->{
            try {
                Runnable update=work.call();
                main.post(()->{ if(token==generation) update.run(); });
            } catch(Exception | OutOfMemoryError ex) {
                main.post(()->{
                    if(token!=generation) return;
                    saving=false;
                    message=ex instanceof IllegalArgumentException && (step==Step.TARGET || step==Step.DIFF || step==Step.CONFIRM || step==Step.DONE) ? ex.getMessage() :
                            step==Step.DONE ? "撤销失败，请重试" :
                            step==Step.CONFIRM ? "导入失败，请返回核对学期和课程后重试" :
                            step==Step.TARGET || step==Step.REVIEW ? "读取学期失败，请重试" :
                            "无法处理图片，请换用清晰的课表截图";
                    status.setValue("");
                });
            }
        });
    }

    void load(Uri uri) {
        run(worker,"正在读取截图",()->{
            Bitmap b=LocalOcr.load(getApplication(),uri);
            return ()->reset(b);
        });
    }

    void reset(Bitmap b) {
        original=b; image=null; words=null; grid=null;
        crop=new Grid();
        crop.cols=new int[]{0,b.getWidth()}; crop.rows=new int[]{0,b.getHeight()};
        drafts.clear(); filter=preview=false;
        go(Step.CROP);
    }

    void rotate() {
        Bitmap b=original;
        run(worker,"正在旋转",()->{
            Matrix m=new Matrix(); m.postRotate(90);
            Bitmap turned=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);
            return ()->reset(turned);
        });
    }

    void autoCrop() {
        Bitmap b=original;
        run(worker,"正在查找课表边界",()->{
            List<Grid.Word> detected=LocalOcr.read(b);
            Grid g=LocalOcr.layout(b,detected,PreferenceUtils.getTotalPeriodCount(getApplication()));
            return ()->{
                if(g.inferred) message="未找到完整表头，请手动调整边框";
                else {
                    int headerHeight=g.rows[1]-g.rows[0];
                    crop.cols= new int[]{0,Math.min(b.getWidth(),g.cols[g.cols.length-1]+b.getWidth()/40)};
                    crop.rows= new int[]{Math.max(0,g.rows[0]-headerHeight*2),Math.min(b.getHeight(),g.rows[g.rows.length-1]+headerHeight/4)};
                }
                go(Step.CROP);
            };
        });
    }

    void recognize() {
        int x=crop.cols[0],y=crop.rows[0],w=crop.cols[1]-x,h=crop.rows[1]-y;
        Bitmap b=original;
        run(worker,"正在本机识别文字和表格",()->{
            Bitmap part=Bitmap.createBitmap(b,x,y,w,h);
            List<Grid.Word> result=LocalOcr.read(part);
            Grid layout=LocalOcr.layout(part,result,PreferenceUtils.getTotalPeriodCount(getApplication()));
            return ()->{image=part; words=result; detectedGrid=layout; detect();};
        });
    }

    void detect() {
        grid=detectedGrid.copy();
        go(Step.GRID);
    }

    void parse() {
        Grid snapshot=grid.copy();
        Bitmap bitmap=image;
        List<Grid.Word> tokens=words;
        run(worker,"正在整理课程和周次",()->{
            List<Draft> parsed=snapshot.parse(tokens,bitmap::getPixel);
            return ()->showReview(parsed);
        });
    }

    private void showReview(List<Draft> parsed) {
        if(parsed.size()>200) { message="识别区域过多，请裁剪后重试"; go(Step.GRID); return; }
        drafts=parsed; filter=preview=false;
        go(Step.REVIEW);
    }

    private AppDatabase db() { return AppDatabase.getInstance(getApplication()); }

    void targets() {
        run(AppExecutors.getInstance().diskIO(),"正在读取学期",()->{
            List<Semester> items=db().semesterDao().getAllSemestersSync();
            return ()->{semesters=items; choice=0; update=false; expandWeekends=false; go(Step.TARGET);};
        });
    }

    void prepare() {
        if(choice==0) {
            target=new Semester();
            target.setName(name.trim()); target.setTotalWeeks(weeks);
            target.setStartDate(monday);
            target.setCurrentWeek(DateUtils.calculateCurrentWeek(monday,weeks));
        } else target=semesters.get(choice-1);
        Semester selected=target;
        List<Draft> selection=new ArrayList<>(drafts);
        boolean compare = choice!=0 && update;
        run(AppExecutors.getInstance().diskIO(),"正在检查重复和时间冲突",()->{
            ImportReview result=new ImportReview(selection,selected.getTotalWeeks(),
                    PreferenceUtils.periodCountFor(getApplication(),selected.getId()),
                    db().courseDao().getCoursesBySemesterSync(selected.getId()), compare);
            ImportPlan preview=compare ? null : result.plan();
            return ()->{review=result; plan=preview; go(compare ? Step.DIFF : Step.CONFIRM);};
        });
    }

    void previewChanges() {
        run(worker,"正在核对改动后的时间冲突",()->{
            ImportPlan result=review.plan();
            return ()->{plan=result; go(Step.CONFIRM);};
        });
    }

    void save() {
        if(saving || plan.changes()==0) return;
        saving=true;
        run(AppExecutors.getInstance().diskIO(),"正在保存课程",()->{
            ImportBatch saved=plan.save(getApplication(),target);
            if (expandWeekends && PreferenceUtils.getWeekMode(getApplication())==PreferenceUtils.WEEK_MODE_NORMAL
                    && ScheduleRules.weekendCount(plan.additions)+ScheduleRules.weekendCount(plan.updates)>0) {
                PreferenceUtils.setWeekMode(getApplication(), PreferenceUtils.WEEK_MODE_SMART);
                saved.expanded=true;
            }
            return ()->{batch=saved; saving=false; go(Step.DONE);};
        });
    }

    void undo() {
        if (saving || batch==null) return;
        saving=true;
        run(AppExecutors.getInstance().diskIO(),"正在撤销本次导入",()->{
            batch.undo(getApplication());
            return ()->{batch=null; saving=false; message="已撤销本次导入"; go(Step.REVIEW);};
        });
    }

    @Override protected void onCleared() {
        generation++;
        worker.shutdownNow();
    }
}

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
    enum Step { PICK, CROP, GRID, REVIEW, TARGET, CONFIRM, DONE }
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
                    message=ex instanceof IllegalArgumentException && step==Step.TARGET ? ex.getMessage() :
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
            return ()->{semesters=items; choice=0; go(Step.TARGET);};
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
        run(AppExecutors.getInstance().diskIO(),"正在检查重复和时间冲突",()->{
            ImportPlan result=ImportPlan.prepare(selection,selected.getTotalWeeks(),
                    PreferenceUtils.periodCountFor(getApplication(),selected.getId()),
                    db().courseDao().getCoursesBySemesterSync(selected.getId()));
            return ()->{plan=result; go(Step.CONFIRM);};
        });
    }

    void save() {
        if(saving || plan.additions.isEmpty()) return;
        saving=true;
        run(AppExecutors.getInstance().diskIO(),"正在保存课程",()->{
            plan.save(getApplication(),target,drafts);
            if (expandWeekends && io.github.link571.timetable.util.ScheduleRules.weekendCount(plan.additions) > 0)
                PreferenceUtils.setWeekMode(getApplication(), PreferenceUtils.WEEK_MODE_SMART);
            return ()->{saving=false; go(Step.DONE);};
        });
    }

    @Override protected void onCleared() {
        generation++;
        worker.shutdownNow();
    }
}

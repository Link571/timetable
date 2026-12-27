package io.github.link571.timetable.recognition;

import android.content.Context;
import android.graphics.*;
import android.view.*;

// Built programmatically with an image and grid, never inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
final class GridOverlay extends View {
    private final Bitmap image;
    private final Grid grid;
    private final float density=getResources().getDisplayMetrics().density;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF area=new RectF();
    private final ScaleGestureDetector zoom;
    private float scale=1, dx,dy, lastX,lastY;
    private int col=-1,row=-1;
    private boolean scaling;

    GridOverlay(Context context, Bitmap image, Grid grid) {
        super(context);
        this.image=image; this.grid=grid;
        setContentDescription("双指缩放图片，拖动蓝线调整识别区域");
        zoom=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector detector) {
                float old=scale;
                scale=Math.max(1,Math.min(6,scale*detector.getScaleFactor()));
                dx=(dx+getWidth()/2f-detector.getFocusX())*scale/old+detector.getFocusX()-getWidth()/2f;
                dy=(dy+getHeight()/2f-detector.getFocusY())*scale/old+detector.getFocusY()-getHeight()/2f;
                layoutImage();
                return true;
            }
        });
    }

    private void layoutImage() {
        float ratio=scale*Math.min((getWidth()-16*density)/image.getWidth(),(getHeight()-16*density)/image.getHeight());
        float w=image.getWidth()*ratio,h=image.getHeight()*ratio;
        float mx=Math.max(0,(w-getWidth())/2+8*density), my=Math.max(0,(h-getHeight())/2+8*density);
        dx=Math.max(-mx,Math.min(mx,dx)); dy=Math.max(-my,Math.min(my,dy));
        area.set(0,0,w,h);
        area.offset((getWidth()-w)/2+dx,(getHeight()-h)/2+dy);
        invalidate();
    }

    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) { layoutImage(); }
    private float x(int i) {return area.left+grid.cols[i]*area.width()/image.getWidth();}
    private float y(int i) {return area.top+grid.rows[i]*area.height()/image.getHeight();}

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawBitmap(image,null,area,paint);
        int n=grid.cols.length-1,m=grid.rows.length-1;
        float l=x(0),t=y(0),r=x(n),b=y(m);
        paint.setColor(0x880b1220);
        canvas.drawRect(area.left,area.top,area.right,t,paint);
        canvas.drawRect(area.left,b,area.right,area.bottom,paint);
        canvas.drawRect(area.left,t,l,b,paint);
        canvas.drawRect(r,t,area.right,b,paint);
        paint.setStrokeWidth(density*1.3f);
        for(int i=0;i<=n;i++){
            paint.setColor(i==col?0xffff8000:0xcc2864ed);
            canvas.drawLine(x(i),t,x(i),b,paint);
            canvas.drawCircle(x(i),t,density*4,paint);
            canvas.drawCircle(x(i),b,density*4,paint);
        }
        for(int i=0;i<=m;i++){
            paint.setColor(i==row?0xffff8000:0xcc2864ed);
            canvas.drawLine(l,y(i),r,y(i),paint);
            canvas.drawCircle(l,y(i),density*4,paint);
            canvas.drawCircle(r,y(i),density*4,paint);
        }
        paint.setColor(Color.WHITE);
    }

    private static void move(int[] lines,int i,int value,int limit) {
        int gap=Math.min(lines.length==2?80:10,limit/(lines.length*2));
        int min=i==0?0:lines[i-1]+gap;
        int max=i==lines.length-1?limit:lines[i+1]-gap;
        if(min<=max) lines[i]=Math.max(min,Math.min(max,value));
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        zoom.onTouchEvent(e);
        float px=e.getX(),py=e.getY();
        if(e.getPointerCount()>1) {scaling=true;col=row=-1;return true;}
        switch(e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                scaling=false;
                float vx=12*density,vy=vx;
                for(int i=0;i<grid.cols.length;i++) if(Math.abs(x(i)-px)<vx){col=i;vx=Math.abs(x(i)-px);}
                for(int i=0;i<grid.rows.length;i++) if(Math.abs(y(i)-py)<vy){row=i;vy=Math.abs(y(i)-py);}
                if(grid.cols.length>2 && col>=0 && row>=0) {
                    if(vx<vy) row=-1; else col=-1;
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if(scaling) break;
                if(col>=0) move(grid.cols,col,Math.round((px-area.left)*image.getWidth()/area.width()),image.getWidth());
                if(row>=0) move(grid.rows,row,Math.round((py-area.top)*image.getHeight()/area.height()),image.getHeight());
                if(col<0 && row<0) { dx+=px-lastX;dy+=py-lastY;layoutImage(); }
                break;
            case MotionEvent.ACTION_UP:
                performClick();
                col=row=-1;
                break;
            case MotionEvent.ACTION_CANCEL: col=row=-1; break;
        }
        lastX=px;lastY=py;invalidate();
        return true;
    }

    @Override public boolean performClick() {super.performClick();return true;}
}

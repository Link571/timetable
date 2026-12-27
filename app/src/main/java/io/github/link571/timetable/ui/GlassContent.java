package io.github.link571.timetable.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.RequiresApi;

/** Replays the screen's display list through a blur limited to the bar bounds. */
public final class GlassContent extends FrameLayout {
    private View bar;
    private boolean floating;
    private int level;
    private Blur blur;

    public GlassContent(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public void setGlass(View bar, boolean floating, int level) {
        if (this.bar == null) {
            bar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> invalidate());
        }
        this.bar = bar;
        this.floating = floating;
        this.level = level;
        invalidate();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        if (Build.VERSION.SDK_INT < 31 || level == 0 || !canvas.isHardwareAccelerated()
                || bar == null || bar.getWidth() == 0) {
            super.dispatchDraw(canvas);
            return;
        }
        if (blur == null) blur = new Blur();
        View host = (View) bar.getParent();
        int left = host.getLeft() + bar.getLeft() - getLeft();
        int top = host.getTop() + bar.getTop() - getTop();
        int w = bar.getWidth(), h = bar.getHeight();
        blur.page.setPosition(0, 0, getWidth(), getHeight());
        Canvas page = blur.page.beginRecording();
        try {
            super.dispatchDraw(page);
        } finally {
            blur.page.endRecording();
        }
        canvas.drawRenderNode(blur.page);
        blur.draw(canvas, left, top, w, h, floating, level, getResources().getDisplayMetrics().density);
    }

    @RequiresApi(31)
    private static final class Blur {
        final RenderNode page = new RenderNode("Page");
        final RenderNode strip = new RenderNode("Navigation backdrop");
        final Path mask = new Path();
        float radius;

        void draw(Canvas canvas, int x, int y, int w, int h, boolean floating, int level, float dp) {
            float next = (level == 2 ? 2.2f : 4f) * dp;
            if (next != radius) {
                radius = next;
                strip.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
            }
            strip.setPosition(x, y, x + w, y + h);
            Canvas sample = strip.beginRecording();
            sample.translate(-x, -y);
            sample.drawRenderNode(page);
            strip.endRecording();
            canvas.save();
            if (floating) {
                mask.rewind();
                mask.addRoundRect(x, y, x + w, y + h, h / 2f, h / 2f, Path.Direction.CW);
                canvas.clipPath(mask);
            }
            canvas.drawRenderNode(strip);
            canvas.restore();
        }
    }
}

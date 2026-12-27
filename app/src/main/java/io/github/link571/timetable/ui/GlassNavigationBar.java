package io.github.link571.timetable.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import androidx.core.graphics.ColorUtils;
import io.github.link571.timetable.R;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/** Keeps Material's navigation items, hit targets and accessibility semantics. */
public final class GlassNavigationBar extends BottomNavigationView {
    private final float dp = getResources().getDisplayMetrics().density;
    private final GradientDrawable surface = new GradientDrawable();
    private final GradientDrawable lens = new GradientDrawable();
    private final GradientDrawable shine = new GradientDrawable();
    private final ValueAnimator slide = new ValueAnimator();
    private float center = -1, stretch;
    private int target = -1, glass;
    private boolean floating, dragging, held;
    private float downX, lift;
    private final ValueAnimator press = new ValueAnimator();
    private final int slop;

    public GlassNavigationBar(Context context, AttributeSet attrs) {
        super(context, attrs);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setBackground(null);
        press.setDuration(170);
        press.addUpdateListener(a -> {
            lift = (float) a.getAnimatedValue();
            invalidate();
        });
        setItemActiveIndicatorEnabled(false);
        setItemPaddingTop(Math.round(11 * dp));
        setItemPaddingBottom(Math.round(11 * dp));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, getWidth(), getHeight(), floating ? getHeight() / 2f : 0);
            }
        });
        setClipToOutline(true);
        slide.setInterpolator(new DecelerateInterpolator());
        slide.addUpdateListener(animation -> {
            center = (float) animation.getAnimatedValue();
            stretch = (float) Math.sin(Math.PI * animation.getAnimatedFraction());
            invalidate();
        });
    }

    public void configure(boolean floating, int glass, int accent) {
        this.floating = floating;
        this.glass = glass;
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        int base = getContext().getColor(R.color.surface_light);
        int ink = getContext().getColor(R.color.text_primary);
        int active = accent;
        int selectedSurface = ColorUtils.blendARGB(base, accent, glass == 2 ? .19f : glass == 1 ? .14f : 0);
        for (int i = 0; i < 16 && ColorUtils.calculateContrast(active, selectedSurface) < 4.5; i++) {
            active = ColorUtils.blendARGB(active, ink, .15f);
        }
        ColorStateList colors = new ColorStateList(new int[][]{
                {android.R.attr.state_checked}, {}}, new int[]{active, ColorUtils.blendARGB(base, ink, .80f)});
        setItemIconTintList(colors);
        setItemTextColor(colors);
        setItemRippleColor(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, glass == 0 ? 38 : 0)));

        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) getLayoutParams();
        int side = floating ? Math.max((int) (20 * dp),
                (int) ((getResources().getDisplayMetrics().widthPixels - 530 * dp) / 2)) : 0;
        int gap = floating ? (int) (8 * dp) : 0;
        params.setMargins(side, gap, side, gap);
        setLayoutParams(params);
        setElevation(floating ? dp * (glass == 0 ? 4 : 1.5f) : 0);
        float radius = floating ? 40 * dp : 0;
        surface.setCornerRadius(radius);
        lens.setCornerRadius(32 * dp);
        shine.setCornerRadius(32 * dp);
        if (glass == 0) {
            surface.setColors(new int[]{base, base});
            lens.setColors(new int[]{base, base});
            surface.setStroke(0, Color.TRANSPARENT);
            lens.setStroke(0, Color.TRANSPARENT);
        } else {
            boolean intense = glass == 2;
            int light = dark ? 0x42FFFFFF : 0xEFFFFFFF;
            int opacity = intense ? 140 : 185;
            surface.setOrientation(GradientDrawable.Orientation.TL_BR);
            surface.setColors(new int[]{ColorUtils.setAlphaComponent(base, opacity + 40),
                    ColorUtils.setAlphaComponent(base, opacity), ColorUtils.setAlphaComponent(base, opacity + 26)});
            surface.setStroke(Math.max(1, Math.round(dp * .7f)), dark ? 0x44FFFFFF : 0x224D5269);
            lens.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            lens.setColors(new int[]{ColorUtils.blendARGB(selectedSurface, base, .18f), selectedSurface,
                    ColorUtils.blendARGB(selectedSurface, base, .08f)});
            lens.setStroke(Math.round(dp), intense ? light : Color.TRANSPARENT);
            shine.setColors(new int[]{dark ? 0x24FFFFFF : 0x80FFFFFF, 0x00FFFFFF});
        }
        slide.cancel();
        target = -1;
        invalidateOutline();
        invalidate();
    }

    private float itemCenter(View item) {
        return ((View) item.getParent()).getLeft() + item.getLeft() + item.getWidth() / 2f;
    }

    private View itemAt(int index) {
        return findViewById(getMenu().getItem(index).getItemId());
    }

    private void lift(boolean down) {
        held = down;
        press.cancel();
        press.setFloatValues(lift, down ? 1f : 0f);
        press.start();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (glass == 0) return super.dispatchTouchEvent(event);
        float x = event.getX();
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = x;
            dragging = false;
            lift(true);
        } else if (action == MotionEvent.ACTION_MOVE && held) {
            if (!dragging && Math.abs(x - downX) > slop) {
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                slide.cancel();
                dragging = true;
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (dragging) {
                float edge = itemAt(0).getWidth() * .44f;
                float next = Math.max(edge, Math.min(getWidth() - edge, x));
                stretch = Math.min(1, Math.abs(next - center) / (28 * dp));
                center = next;
                invalidate();
                return true;
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            lift(false);
            if (dragging) {
                dragging = false;
                target = -2;
                if (action == MotionEvent.ACTION_UP && event.getY() >= -slop && event.getY() <= getHeight() + slop) {
                    View nearest = itemAt(0);
                    for (int i = 1; i < getMenu().size(); i++) {
                        View item = itemAt(i);
                        if (Math.abs(x - itemCenter(item)) < Math.abs(x - itemCenter(nearest))) nearest = item;
                    }
                    nearest.performClick();
                }
                invalidate();
                return true;
            }
        }
        return super.dispatchTouchEvent(event);
    }

    private void moveLens(int x) {
        if (dragging || target == x) return;
        slide.cancel();
        if (target == -1) {
            center = x;
            stretch = 0;
        } else {
            slide.setFloatValues(center, x);
            slide.setDuration(glass == 2 ? 320 : 220);
            slide.start();
        }
        target = x;
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        int h = getHeight();
        surface.setBounds(0, 0, getWidth(), h);
        surface.draw(canvas);
        View item = findViewById(getSelectedItemId());
        if (glass != 0 && item != null && item.getWidth() > 0) {
            moveLens(Math.round(itemCenter(item)));
            float energy = Math.max(lift, stretch);
            boolean intense = glass == 2;
            int inset = Math.round((4 - 3 * energy) * dp);
            int half = (int) ((item.getWidth() / 2f - 4 * dp)
                    * (1 + stretch * (intense ? .26f : .12f) + lift * .06f));
            float cx = Math.max(half, Math.min(getWidth() - half, center));
            lens.setBounds((int) cx - half, inset, (int) cx + half, h - inset);
            lens.setAlpha((int) (235 - energy * (intense ? 120 : 65)));
            lens.draw(canvas);
            if (intense && energy > 0) {
                shine.setBounds((int) cx - half + inset, inset, (int) cx + half - inset, h / 2);
                shine.setAlpha((int) (255 * energy));
                shine.draw(canvas);
            }
            for (int i = 0; i < getMenu().size(); i++) {
                View tab = itemAt(i);
                float proximity = Math.max(0, 1 - Math.abs(center - itemCenter(tab)) / tab.getWidth());
                float scale = 1 + energy * proximity * (intense ? .18f : .10f);
                tab.setScaleX(scale);
                tab.setScaleY(scale);
            }
        }
        super.dispatchDraw(canvas);
    }

    @Override protected void onDetachedFromWindow() {
        slide.cancel();
        press.cancel();
        lift = 0;
        held = dragging = false;
        target = -1;
        super.onDetachedFromWindow();
    }
}

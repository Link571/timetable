package io.github.link571.timetable.ui.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

/** Gives horizontal gestures to the timetable before child cards consume them. */
public class WeekSwipeLayout extends FrameLayout {

    public interface OnSwipeListener {
        void onSwipeStart();
        void onSwipeMove(float distanceX, float distanceY);
        void onSwipeEnd(float distanceX, float distanceY, boolean cancelled);
    }

    private final int touchSlop;
    private float downX;
    private float downY;
    private boolean horizontalGesture;
    private OnSwipeListener swipeListener;

    public WeekSwipeLayout(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setOverScrollMode(OVER_SCROLL_NEVER);
    }

    public void setOnSwipeListener(@Nullable OnSwipeListener listener) {
        swipeListener = listener;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getRawX();
                downY = event.getRawY();
                horizontalGesture = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (!horizontalGesture) {
                    float distanceX = event.getRawX() - downX;
                    float distanceY = event.getRawY() - downY;
                    if (Math.abs(distanceX) > touchSlop
                            && Math.abs(distanceX) > Math.abs(distanceY) * 1.2f) {
                        horizontalGesture = true;
                        requestDisallowInterceptTouchEvent(true);
                        if (swipeListener != null) {
                            swipeListener.onSwipeStart();
                        }
                        return true;
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                horizontalGesture = false;
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!horizontalGesture) {
            // A non-clickable header or gap has no child to intercept on MOVE.
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE) onInterceptTouchEvent(event);
            if (!horizontalGesture) return true;
        }

        float distanceX = event.getRawX() - downX;
        float distanceY = event.getRawY() - downY;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (swipeListener != null) {
                    swipeListener.onSwipeMove(distanceX, distanceY);
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (swipeListener != null) {
                    swipeListener.onSwipeEnd(distanceX, distanceY, false);
                }
                finishGesture();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (swipeListener != null) {
                    swipeListener.onSwipeEnd(distanceX, distanceY, true);
                }
                finishGesture();
                return true;
            default:
                return true;
        }
    }

    private void finishGesture() {
        horizontalGesture = false;
        requestDisallowInterceptTouchEvent(false);
    }
}

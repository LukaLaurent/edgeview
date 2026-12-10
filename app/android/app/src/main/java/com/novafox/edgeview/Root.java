package com.novafox.edgeview;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.widget.FrameLayout;

@SuppressLint("ViewConstructor")
final class Root extends FrameLayout {
    interface Pull {
        boolean allowed();

        void move(float distance);

        void end(boolean open);
    }

    private final Pull pull;
    private final float density;
    private VelocityTracker speed;
    private float zone;
    private float startX;
    private float startY;
    private float distance;
    private boolean tracking;
    private boolean dragging;

    Root(Context context, Pull pull) {
        super(context);
        this.pull = pull;
        density = getResources().getDisplayMetrics().density;
    }

    void setZone(int dp) {
        zone = dp * density;
    }

    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallow) {
        if (!tracking) super.requestDisallowInterceptTouchEvent(disallow);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        follow(event);
        return dragging;
    }

    @Override
    @SuppressLint("ClickableViewAccessibility")
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() != MotionEvent.ACTION_DOWN) follow(event);
        return true;
    }

    private void follow(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                stop();
                if (event.getY() <= zone && pull.allowed()) {
                    tracking = true;
                    distance = 0;
                    startX = event.getX();
                    startY = event.getY();
                    speed = VelocityTracker.obtain();
                    speed.addMovement(event);
                }
                return;
            case MotionEvent.ACTION_MOVE:
                if (!tracking) return;
                speed.addMovement(event);
                float down = event.getY() - startY;
                float side = Math.abs(event.getX() - startX);
                if (!dragging && side > 24 * density && side > down) {
                    stop();
                    return;
                }
                distance = down;
                if (!dragging && down > 16 * density && down > side * 1.2f) dragging = true;
                if (dragging) pull.move(Math.max(0, down));
                return;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    speed.addMovement(event);
                    speed.computeCurrentVelocity(1000);
                    float velocity = speed.getYVelocity();
                    pull.end(velocity > -300 * density && (velocity > 400 * density || distance > 90 * density));
                }
                stop();
                return;
            case MotionEvent.ACTION_CANCEL:
                if (tracking && (dragging || distance > 8 * density)) pull.end(true);
                stop();
                return;
            default:
        }
    }

    private void stop() {
        tracking = false;
        dragging = false;
        if (speed != null) speed.recycle();
        speed = null;
    }
}

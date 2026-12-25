package com.kaelthr.xinxia;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.AccelerateDecelerateInterpolator;

/**
 * Theme transition overlay. The old screen snapshot is drawn as one hardware
 * mesh whose vertex alpha forms a continuous diagonal gradient from the
 * top-left to the bottom-right. No slices, no reveal line, no blur.
 */
public class ThemeWaveView extends View {
    public static final long DURATION = 1500L;
    private static final int MESH = 8;
    private static final float GRADIENT_BAND = 0.90f;

    private final Bitmap snapshot;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float[] verts = new float[(MESH + 1) * (MESH + 1) * 2];
    private final int[] colors = new int[(MESH + 1) * (MESH + 1)];
    private ValueAnimator animator;
    private float progress = 0f;
    private boolean started = false;
    private float width = 1f;
    private float height = 1f;

    public ThemeWaveView(Context context, boolean oldDark, Bitmap snapshot) {
        super(context);
        this.snapshot = snapshot;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        width = Math.max(1, w);
        height = Math.max(1, h);
        int n = MESH + 1;
        for (int y = 0; y <= MESH; y++) {
            for (int x = 0; x <= MESH; x++) {
                int i = y * n + x;
                verts[i * 2] = width * x / MESH;
                verts[i * 2 + 1] = height * y / MESH;
            }
        }
    }

    public void start() {
        if (started) {
            return;
        }
        started = true;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(DURATION);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                progress = (float) animation.getAnimatedValue();
                invalidate();
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                ViewParent parent = getParent();
                if (parent instanceof ViewGroup) {
                    ((ViewGroup) parent).removeView(ThemeWaveView.this);
                }
                recycleSnapshot();
            }
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        recycleSnapshot();
        super.onDetachedFromWindow();
    }

    private void recycleSnapshot() {
        if (snapshot != null && !snapshot.isRecycled()) {
            snapshot.recycle();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (snapshot == null || snapshot.isRecycled()) {
            return;
        }
        float front = -GRADIENT_BAND + progress * (1f + 2f * GRADIENT_BAND);
        float s0 = front - GRADIENT_BAND;
        int n = MESH + 1;
        for (int y = 0; y < n; y++) {
            float ny = y / (float) MESH;
            for (int x = 0; x < n; x++) {
                float nx = x / (float) MESH;
                float t = (nx * width + ny * height) / (width + height);
                float alpha = (t - s0) / GRADIENT_BAND;
                if (alpha < 0f) {
                    alpha = 0f;
                } else if (alpha > 1f) {
                    alpha = 1f;
                }
                colors[y * n + x] = Color.argb(Math.round(alpha * 255f), 255, 255, 255);
            }
        }
        canvas.drawBitmapMesh(snapshot, MESH, MESH, verts, 0, colors, 0, paint);
    }
}

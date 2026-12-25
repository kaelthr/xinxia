package com.kaelthr.xinxia;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.AccelerateDecelerateInterpolator;

/**
 * Theme transition overlay. The old screen snapshot is partitioned into
 * diagonal slices, each drawn with a slightly different alpha, producing a
 * full-screen gradient fade from top-left to bottom-right. There is no hard
 * reveal line and no blur; the new theme sits underneath.
 */
public class ThemeWaveView extends View {
    public static final long DURATION = 1500L;
    private static final int SLICES = 48;
    private static final float GRADIENT_BAND = 0.90f;

    private final Bitmap snapshot;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();
    private ValueAnimator animator;
    private float progress = 0f;
    private boolean started = false;

    public ThemeWaveView(Context context, boolean oldDark, Bitmap snapshot) {
        super(context);
        this.snapshot = snapshot;
        if (snapshot != null) {
            srcRect.set(0, 0, snapshot.getWidth(), snapshot.getHeight());
        }
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        dstRect.set(0, 0, w, h);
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
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f || snapshot == null || snapshot.isRecycled()) {
            return;
        }
        // Rotated y is proportional to the normalized diagonal coordinate.
        double angle = -Math.atan2(h, w);
        float diagonalMax = (float) (w * -Math.sin(angle) + h * Math.cos(angle));
        float front = -GRADIENT_BAND + progress * (1f + 2f * GRADIENT_BAND);
        float s0 = front - GRADIENT_BAND;
        float big = w + h;
        float sliceHeight = diagonalMax / SLICES;
        int saveBase = canvas.save();
        canvas.rotate((float) Math.toDegrees(angle));
        for (int i = 0; i < SLICES; i++) {
            float mid = (i + 0.5f) / SLICES;
            float alpha = (mid - s0) / GRADIENT_BAND;
            if (alpha <= 0f) {
                continue;
            }
            if (alpha > 1f) {
                alpha = 1f;
            }
            int ySave = canvas.save();
            canvas.clipRect(-big, i * sliceHeight, big, (i + 1) * sliceHeight);
            canvas.rotate((float) -Math.toDegrees(angle));
            paint.setAlpha(Math.round(alpha * 255f));
            canvas.drawBitmap(snapshot, srcRect, dstRect, paint);
            canvas.restoreToCount(ySave);
        }
        canvas.restoreToCount(saveBase);
    }
}

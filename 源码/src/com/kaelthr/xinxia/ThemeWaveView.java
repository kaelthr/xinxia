package com.kaelthr.xinxia;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.AccelerateDecelerateInterpolator;

/**
 * Theme transition veil. The previous screen (a bitmap snapshot) retreats
 * from the top-left toward the bottom-right behind a moving, irregular wave.
 * The whole old snapshot edge is blurred with the platform's hardware blur.
 * Drawing is hardware accelerated and allocates no objects per frame.
 */
public class ThemeWaveView extends View {
    public static final long DURATION = 1500L;
    private static final int SAMPLES = 48;

    private final boolean oldDark;
    private final Bitmap snapshot;
    private final Paint oldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path oldRegion = new Path();
    private final float[] edge = new float[SAMPLES + 1];
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();
    private ValueAnimator animator;
    private float progress = 0f;
    private boolean started = false;

    public ThemeWaveView(Context context, boolean oldDark, Bitmap snapshot) {
        super(context);
        this.oldDark = oldDark;
        this.snapshot = snapshot;
        if (snapshot != null) {
            srcRect.set(0, 0, snapshot.getWidth(), snapshot.getHeight());
        }
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        oldPaint.setStyle(Paint.Style.FILL);
        bitmapPaint.setStyle(Paint.Style.FILL);
        if (Build.VERSION.SDK_INT >= 31) {
            float radius = 52f * getResources().getDisplayMetrics().density;
            setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        dstRect.set(0, 0, w, h);
        int[] colors = oldDark
                ? new int[]{0xFF060812, 0xFF0A0D18, 0xFF0B0815}
                : new int[]{0xFFF5F7FC, 0xFFEEF2FB, 0xFFF7F4FB};
        oldPaint.setShader(new LinearGradient(0f, 0f, w, h, colors, null, Shader.TileMode.CLAMP));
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
        if (w <= 0f || h <= 0f) {
            return;
        }
        float front = -0.18f + 1.36f * progress;
        float amp = h * 0.055f;
        for (int i = 0; i <= SAMPLES; i++) {
            edge[i] = edgeY(w * i / SAMPLES, w, h, front, amp);
        }

        oldRegion.reset();
        oldRegion.moveTo(0f, h);
        oldRegion.lineTo(0f, edge[0]);
        for (int i = 1; i <= SAMPLES; i++) {
            oldRegion.lineTo(w * i / SAMPLES, edge[i]);
        }
        oldRegion.lineTo(w, h);
        oldRegion.close();

        int save = canvas.save();
        canvas.clipPath(oldRegion);
        if (snapshot != null && !snapshot.isRecycled()) {
            canvas.drawBitmap(snapshot, srcRect, dstRect, bitmapPaint);
        } else {
            canvas.drawRect(dstRect, oldPaint);
        }
        canvas.restoreToCount(save);
    }

    private float edgeY(float x, float w, float h, float front, float amp) {
        float nx = x / w;
        float base = h * (2f * front - nx);
        float phase = progress * 2.6f;
        float wave = (float) Math.sin(nx * Math.PI * 2f * 1.35f + phase);
        float ripple = (float) Math.sin(nx * Math.PI * 2f * 3.1f - progress * 3.4f);
        return base + amp * wave + amp * 0.38f * ripple;
    }
}

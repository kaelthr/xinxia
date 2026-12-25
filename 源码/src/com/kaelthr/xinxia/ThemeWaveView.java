package com.kaelthr.xinxia;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.AccelerateDecelerateInterpolator;

/**
 * Theme transition veil. The previous theme's gradient retreats from the
 * top-left toward the bottom-right behind a moving, multi-frequency wave.
 * Drawing is hardware accelerated and allocates no objects per frame.
 */
public class ThemeWaveView extends View {
    private static final long DURATION = 900L;
    private static final int SAMPLES = 64;

    private final boolean oldDark;
    private final Paint oldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path oldRegion = new Path();
    private final Path crest = new Path();
    private ValueAnimator animator;
    private float progress = 0f;
    private boolean started = false;

    public ThemeWaveView(Context context, boolean oldDark) {
        super(context);
        this.oldDark = oldDark;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        oldPaint.setStyle(Paint.Style.FILL);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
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
        super.onDetachedFromWindow();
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

        oldRegion.reset();
        crest.reset();
        float y0 = edgeY(0f, w, h, front, amp);
        crest.moveTo(0f, y0);
        oldRegion.moveTo(0f, h);
        oldRegion.lineTo(0f, y0);
        for (int i = 1; i <= SAMPLES; i++) {
            float x = w * i / SAMPLES;
            float y = edgeY(x, w, h, front, amp);
            crest.lineTo(x, y);
            oldRegion.lineTo(x, y);
        }
        oldRegion.lineTo(w, h);
        oldRegion.close();

        int save = canvas.save();
        canvas.clipPath(oldRegion);
        canvas.drawRect(0f, 0f, w, h, oldPaint);
        canvas.restoreToCount(save);

        float density = getResources().getDisplayMetrics().density;
        glowPaint.setColor(oldDark ? 0xFF78B4FF : 0xFF4F8DFF);
        glowPaint.setAlpha(oldDark ? 26 : 22);
        glowPaint.setStrokeWidth(36f * density);
        canvas.drawPath(crest, glowPaint);
        glowPaint.setAlpha(oldDark ? 38 : 30);
        glowPaint.setStrokeWidth(22f * density);
        canvas.drawPath(crest, glowPaint);
        glowPaint.setAlpha(oldDark ? 62 : 46);
        glowPaint.setStrokeWidth(9f * density);
        canvas.drawPath(crest, glowPaint);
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

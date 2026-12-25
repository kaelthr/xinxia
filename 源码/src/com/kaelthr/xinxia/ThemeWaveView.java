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
import android.widget.FrameLayout;

/**
 * Theme transition overlay. A sharp old-screen snapshot retreats from the
 * top-left toward the bottom-right behind a moving, irregular wave. Only a
 * narrow band around the wave edge gets the hardware blur; the rest of the
 * old screen and the newly revealed screen stay sharp.
 */
public class ThemeWaveView extends FrameLayout {
    public static final long DURATION = 1500L;
    private static final int SAMPLES = 48;
    private static final float EDGE_BAND_FACTOR = 0.16f;

    private final Bitmap snapshot;
    private final LayerView sharpLayer;
    private final LayerView edgeLayer;
    private ValueAnimator animator;
    private float progress = 0f;
    private boolean started = false;

    public ThemeWaveView(Context context, boolean oldDark, Bitmap snapshot) {
        super(context);
        this.snapshot = snapshot;
        setWillNotDraw(true);
        setClickable(false);
        setFocusable(false);
        sharpLayer = new LayerView(context, oldDark, false);
        edgeLayer = new LayerView(context, oldDark, true);
        addView(sharpLayer, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(edgeLayer, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        if (Build.VERSION.SDK_INT >= 31) {
            float radius = 224f * getResources().getDisplayMetrics().density;
            edgeLayer.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
        } else {
            edgeLayer.setVisibility(GONE);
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
                sharpLayer.invalidate();
                edgeLayer.invalidate();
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

    private float[] computeEdge(int w, int h) {
        float[] edge = new float[SAMPLES + 1];
        float front = -0.18f + 1.36f * progress;
        float amp = h * 0.055f;
        for (int i = 0; i <= SAMPLES; i++) {
            float nx = (float) i / SAMPLES;
            float x = w * nx;
            float base = h * (2f * front - x / w);
            float phase = progress * 2.6f;
            float wave = (float) Math.sin(nx * Math.PI * 2f * 1.35f + phase);
            float ripple = (float) Math.sin(nx * Math.PI * 2f * 3.1f - progress * 3.4f);
            edge[i] = base + amp * wave + amp * 0.38f * ripple;
        }
        return edge;
    }

    private final class LayerView extends View {
        private final boolean edgeBand;
        private final Paint oldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Path region = new Path();
        private final Rect srcRect = new Rect();
        private final Rect dstRect = new Rect();

        LayerView(Context context, boolean oldDark, boolean edgeBand) {
            super(context);
            this.edgeBand = edgeBand;
            setWillNotDraw(false);
            setClickable(false);
            setFocusable(false);
            oldPaint.setStyle(Paint.Style.FILL);
            bitmapPaint.setStyle(Paint.Style.FILL);
            if (snapshot != null) {
                srcRect.set(0, 0, snapshot.getWidth(), snapshot.getHeight());
            }
            int[] colors = oldDark
                    ? new int[]{0xFF060812, 0xFF0A0D18, 0xFF0B0815}
                    : new int[]{0xFFF5F7FC, 0xFFEEF2FB, 0xFFF7F4FB};
            oldPaint.setShader(new LinearGradient(0f, 0f, 1f, 1f, colors, null, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            dstRect.set(0, 0, w, h);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) {
                return;
            }
            float[] edge = computeEdge((int) w, (int) h);
            int oldAlpha = Math.round(255f * (1f - progress));
            if (oldAlpha <= 0) {
                return;
            }
            region.reset();
            if (!edgeBand) {
                float half = h * EDGE_BAND_FACTOR;
                region.moveTo(0f, h);
                region.lineTo(0f, edge[0] + half);
                for (int i = 1; i <= SAMPLES; i++) {
                    region.lineTo(w * i / SAMPLES, edge[i] + half);
                }
                region.lineTo(w, h);
            } else {
                float half = h * EDGE_BAND_FACTOR;
                region.moveTo(0f, edge[0] - half);
                for (int i = 1; i <= SAMPLES; i++) {
                    region.lineTo(w * i / SAMPLES, edge[i] - half);
                }
                for (int i = SAMPLES; i >= 0; i--) {
                    region.lineTo(w * i / SAMPLES, edge[i] + half);
                }
            }
            region.close();
            int save = canvas.save();
            canvas.clipPath(region);
            if (snapshot != null && !snapshot.isRecycled()) {
                bitmapPaint.setAlpha(oldAlpha);
                canvas.drawBitmap(snapshot, srcRect, dstRect, bitmapPaint);
            } else {
                oldPaint.setAlpha(oldAlpha);
                canvas.drawRect(dstRect, oldPaint);
            }
            canvas.restoreToCount(save);
        }
    }
}

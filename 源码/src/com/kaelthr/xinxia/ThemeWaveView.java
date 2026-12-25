package com.kaelthr.xinxia;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.AccelerateDecelerateInterpolator;

/**
 * Theme transition veil. The previous screen (a bitmap snapshot) retreats
 * from the top-left toward the bottom-right behind one moving, irregular wave.
 * The wave edge has a continuous alpha gradient, not stacked hard bands.
 * Drawing is hardware accelerated and allocates no objects per frame.
 */
public class ThemeWaveView extends View {
    public static final long DURATION = 1500L;
    private static final int SAMPLES = 56;
    private static final float SOFT_HEIGHT_FACTOR = 0.20f;

    private final boolean oldDark;
    private final Bitmap snapshot;
    private final Paint oldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint bandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path oldRegion = new Path();
    private final Path band = new Path();
    private final Path crest = new Path();
    private final float[] edge = new float[SAMPLES + 1];
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();
    private final Matrix alphaMatrix = new Matrix();
    private final float[] alphaValues = new float[9];
    private LinearGradient alphaShader;
    private ComposeShader bandShader;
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
        setLayerType(LAYER_TYPE_HARDWARE, null);
        oldPaint.setStyle(Paint.Style.FILL);
        bitmapPaint.setStyle(Paint.Style.FILL);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        dstRect.set(0, 0, w, h);
        int[] colors = oldDark
                ? new int[]{0xFF060812, 0xFF0A0D18, 0xFF0B0815}
                : new int[]{0xFFF5F7FC, 0xFFEEF2FB, 0xFFF7F4FB};
        oldPaint.setShader(new LinearGradient(0f, 0f, w, h, colors, null, Shader.TileMode.CLAMP));

        Shader baseShader;
        if (snapshot != null) {
            BitmapShader bs = new BitmapShader(snapshot, Shader.TileMode.CLAMP,
                    Shader.TileMode.CLAMP);
            Matrix bitmapMatrix = new Matrix();
            bitmapMatrix.setScale(w / (float) snapshot.getWidth(),
                    h / (float) snapshot.getHeight());
            bs.setLocalMatrix(bitmapMatrix);
            baseShader = bs;
        } else {
            baseShader = oldPaint.getShader();
        }
        alphaShader = new LinearGradient(0f, 0f, 1f, 0f,
                new int[]{0x00FFFFFF, 0xFFFFFFFF}, null, Shader.TileMode.CLAMP);
        bandShader = new ComposeShader(baseShader, alphaShader, PorterDuff.Mode.DST_IN);
        bandPaint.setShader(bandShader);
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
        crest.reset();
        crest.moveTo(0f, edge[0]);
        oldRegion.moveTo(0f, h);
        oldRegion.lineTo(0f, edge[0]);
        for (int i = 1; i <= SAMPLES; i++) {
            float x = w * i / SAMPLES;
            crest.lineTo(x, edge[i]);
            oldRegion.lineTo(x, edge[i]);
        }
        oldRegion.lineTo(w, h);
        oldRegion.close();

        int save = canvas.save();
        canvas.clipPath(oldRegion);
        drawOld(canvas);
        canvas.restoreToCount(save);

        // One wave band with a continuous alpha ramp along the diagonal.
        float bandHeight = h * SOFT_HEIGHT_FACTOR;
        float bandDiag = SOFT_HEIGHT_FACTOR * 0.5f;
        float s0 = front - bandDiag;
        alphaValues[0] = 1f / (2f * w * bandDiag);
        alphaValues[1] = 1f / (2f * h * bandDiag);
        alphaValues[2] = -s0 / bandDiag;
        alphaValues[3] = 0f;
        alphaValues[4] = 0f;
        alphaValues[5] = 0f;
        alphaValues[6] = 0f;
        alphaValues[7] = 0f;
        alphaValues[8] = 1f;
        alphaMatrix.setValues(alphaValues);
        alphaShader.setLocalMatrix(alphaMatrix);

        band.reset();
        band.moveTo(0f, edge[0] - bandHeight);
        for (int i = 1; i <= SAMPLES; i++) {
            band.lineTo(w * i / SAMPLES, edge[i] - bandHeight);
        }
        for (int i = SAMPLES; i >= 0; i--) {
            band.lineTo(w * i / SAMPLES, edge[i]);
        }
        band.close();
        save = canvas.save();
        canvas.clipPath(band);
        canvas.drawRect(dstRect, bandPaint);
        canvas.restoreToCount(save);

        oldPaint.setAlpha(255);
        bitmapPaint.setAlpha(255);
        float density = getResources().getDisplayMetrics().density;
        glowPaint.setColor(oldDark ? 0xFF78B4FF : 0xFF4F8DFF);
        glowPaint.setAlpha(oldDark ? 20 : 16);
        glowPaint.setStrokeWidth(24f * density);
        canvas.drawPath(crest, glowPaint);
        glowPaint.setAlpha(oldDark ? 42 : 30);
        glowPaint.setStrokeWidth(7f * density);
        canvas.drawPath(crest, glowPaint);
    }

    private void drawOld(Canvas canvas) {
        if (snapshot != null && !snapshot.isRecycled()) {
            bitmapPaint.setAlpha(255);
            canvas.drawBitmap(snapshot, srcRect, dstRect, bitmapPaint);
        } else {
            oldPaint.setAlpha(255);
            canvas.drawRect(dstRect, oldPaint);
        }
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

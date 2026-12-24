package com.kaelthr.xinxia;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

public class SplashActivity extends Activity {
    @Override
    protected void attachBaseContext(Context newBase) {
        ThemePrefs.apply(newBase);
        super.attachBaseContext(newBase);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        applySystemBars();

        final View content = findViewById(R.id.splash_content);
        final View halo = findViewById(R.id.splash_halo);
        final View logo = findViewById(R.id.splash_logo);
        final View title = findViewById(R.id.splash_title);
        final View line = findViewById(R.id.splash_line);
        final View sub = findViewById(R.id.splash_sub);

        halo.setAlpha(0f);
        halo.setScaleX(0.7f);
        halo.setScaleY(0.7f);
        halo.animate()
                .alpha(1f)
                .scaleX(1.08f)
                .scaleY(1.08f)
                .setDuration(860)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        logo.setAlpha(0f);
        logo.setScaleX(0.72f);
        logo.setScaleY(0.72f);
        logo.setTranslationY(dp(8));
        logo.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setStartDelay(50)
                .setDuration(680)
                .setInterpolator(new OvershootInterpolator(1.05f))
                .start();

        title.setAlpha(0f);
        title.setTranslationY(dp(18));
        title.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(190)
                .setDuration(440)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        line.setAlpha(0f);
        line.setScaleX(0.15f);
        line.animate()
                .alpha(1f)
                .scaleX(1f)
                .setStartDelay(310)
                .setDuration(320)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        sub.setAlpha(0f);
        sub.setTranslationY(dp(10));
        sub.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(370)
                .setDuration(380)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                content.animate()
                        .alpha(0f)
                        .scaleX(1.04f)
                        .scaleY(1.04f)
                        .translationY(-dp(8))
                        .setDuration(220)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        startActivity(new Intent(SplashActivity.this, MainActivity.class));
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                        finish();
                    }
                }, 230);
            }
        }, 1100);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void applySystemBars() {
        int flags = getWindow().getDecorView().getSystemUiVisibility();
        boolean dark = ThemePrefs.isDark(this);
        if (dark) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(dark ? 0 : mask, mask);
            }
        }
    }
}

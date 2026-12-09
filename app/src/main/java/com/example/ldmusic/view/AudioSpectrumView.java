package com.example.ldmusic.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

public class AudioSpectrumView extends View {

    public static final int MODE_BARS = 0;
    public static final int MODE_WAVE = 1;
    public static final int MODE_PULSE = 2;

    private Paint paint;
    private Paint peakPaint;
    private Paint reflectPaint;
    private RectF rectF;

    private int barCount = 24;
    private float[] barHeights;
    private float[] targetHeights;
    private float[] peakHeights;

    private int startColor = 0xFF667eea;
    private int endColor = 0xFF764ba2;

    private int animationSpeed = 50;
    private int barWidth = 10;
    private int mode = MODE_BARS;

    private boolean isAnimating = false;
    private Handler handler;
    private Runnable animationRunnable;
    private float phase = 0;

    private static final float SMOOTH_FACTOR = 0.12f;
    private static final float PEAK_DECAY = 0.008f;

    public AudioSpectrumView(Context context) {
        this(context, null);
    }

    public AudioSpectrumView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public AudioSpectrumView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);

        peakPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        peakPaint.setStyle(Paint.Style.FILL);
        peakPaint.setAlpha(180);

        reflectPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        reflectPaint.setStyle(Paint.Style.FILL);

        rectF = new RectF();
        barHeights = new float[barCount];
        targetHeights = new float[barCount];
        peakHeights = new float[barCount];

        handler = new Handler(Looper.getMainLooper());
        animationRunnable = new Runnable() {
            @Override
            public void run() {
                if (isAnimating) {
                    updateBars();
                    handler.postDelayed(this, calculateDelay(animationSpeed));
                }
            }
        };
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        paint.setShader(new LinearGradient(0, 0, 0, h, startColor, endColor, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getWidth() == 0 || getHeight() == 0) return;

        switch (mode) {
            case MODE_WAVE:
                drawWave(canvas);
                break;
            case MODE_PULSE:
                drawPulse(canvas);
                break;
            default:
                drawBars(canvas);
                break;
        }
    }

    private void drawBars(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        int totalBarWidth = barCount * barWidth;
        int spacing = (width - totalBarWidth) / (barCount + 1);
        if (spacing < 1) spacing = 1;

        for (int i = 0; i < barCount; i++) {
            float left = spacing + i * (barWidth + spacing);
            float right = left + barWidth;
            float barH = barHeights[i] * height * 0.82f;
            float top = height - barH;

            float radius = Math.min(barWidth / 2f, 6f);
            rectF.set(left, top, right, height);
            canvas.drawRoundRect(rectF, radius, radius, paint);

            float peakY = height - peakHeights[i] * height * 0.82f;
            if (peakY < height - 4) {
                peakPaint.setColor(startColor);
                peakPaint.setAlpha(160);
                canvas.drawRoundRect(left, peakY, right, peakY + 3f, 1.5f, 1.5f, peakPaint);
            }

            float reflectH = barH * 0.15f;
            reflectPaint.setColor(startColor);
            reflectPaint.setAlpha(20);
            canvas.drawRect(left, height, right, height + reflectH, reflectPaint);
        }
    }

    private void drawWave(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        float midY = height * 0.5f;

        for (int i = 0; i < barCount; i++) {
            float x = (float) i / (barCount - 1) * width;
            float h = barHeights[i] * height * 0.38f;

            paint.setAlpha(220);
            float radius = Math.max(barWidth / 2f, 4f);
            canvas.drawRoundRect(x - radius, midY - h, x + radius, midY + h, radius, radius, paint);

            float peakH = peakHeights[i] * height * 0.38f;
            peakPaint.setColor(startColor);
            peakPaint.setAlpha(100);
            canvas.drawRoundRect(x - radius, midY - peakH - 4, x + radius, midY - peakH, radius * 0.5f, radius * 0.5f, peakPaint);
        }
    }

    private void drawPulse(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        float centerX = width / 2f;
        float centerY = height / 2f;
        float baseRadius = Math.min(width, height) * 0.22f;

        int count = Math.min(barCount, 36);
        for (int i = 0; i < count; i++) {
            float angle = (float) (i * 2 * Math.PI / count);
            float h = barHeights[i % barHeights.length] * baseRadius * 1.6f;

            float x1 = centerX + (float) (baseRadius * Math.cos(angle));
            float y1 = centerY + (float) (baseRadius * Math.sin(angle));
            float x2 = centerX + (float) ((baseRadius + h) * Math.cos(angle));
            float y2 = centerY + (float) ((baseRadius + h) * Math.sin(angle));

            paint.setAlpha(200);
            paint.setStrokeWidth(Math.max(barWidth * 0.6f, 3f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawLine(x1, y1, x2, y2, paint);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(40);
        canvas.drawCircle(centerX, centerY, baseRadius * 0.6f, paint);
        paint.setAlpha(255);
    }

    private void updateBars() {
        phase += 0.06f + (animationSpeed / 800f);

        for (int i = 0; i < barCount; i++) {
            float centerDist = Math.abs(i - barCount / 2f) / (barCount / 2f);
            float base = (float) (0.3f + 0.45f * (1f - centerDist * centerDist));
            float wave1 = (float) Math.sin(phase + i * 0.45f) * 0.28f;
            float wave2 = (float) Math.sin(phase * 1.6f + i * 0.3f) * 0.12f;
            float random = (float) (Math.random() * 0.08f - 0.04f);

            targetHeights[i] = Math.max(0.04f, Math.min(1f, base + wave1 + wave2 + random));
            barHeights[i] += (targetHeights[i] - barHeights[i]) * SMOOTH_FACTOR;

            if (barHeights[i] > peakHeights[i]) {
                peakHeights[i] = barHeights[i];
            } else {
                peakHeights[i] = Math.max(0, peakHeights[i] - PEAK_DECAY);
            }
        }
        invalidate();
    }

    public void startAnimation() {
        if (isAnimating && handler != null && animationRunnable != null) return;
        isAnimating = true;
        if (handler != null && animationRunnable != null) {
            handler.postDelayed(animationRunnable, calculateDelay(animationSpeed));
        }
    }

    public void stopAnimation() {
        isAnimating = false;
        if (handler != null) handler.removeCallbacks(animationRunnable);
        for (int i = 0; i < barHeights.length; i++) {
            barHeights[i] = 0;
            targetHeights[i] = 0;
            peakHeights[i] = 0;
        }
        invalidate();
    }

    private long calculateDelay(int speed) {
        speed = Math.max(1, Math.min(100, speed));
        return 2000 - (long) (1950) * speed / 100;
    }

    public void setBarColor(int color) {
        this.startColor = color;
        this.endColor = shiftColor(color, 0.7f);
        if (getWidth() > 0 && getHeight() > 0) {
            paint.setShader(new LinearGradient(0, 0, 0, getHeight(), startColor, endColor, Shader.TileMode.CLAMP));
        }
        invalidate();
    }

    public void setColorTheme(int startColor, int endColor) {
        this.startColor = startColor;
        this.endColor = endColor;
        if (getWidth() > 0 && getHeight() > 0) {
            paint.setShader(new LinearGradient(0, 0, 0, getHeight(), startColor, endColor, Shader.TileMode.CLAMP));
        }
        invalidate();
    }

    public void setAnimationSpeed(int speed) {
        this.animationSpeed = speed;
    }

    public void setBarWidth(int width) {
        this.barWidth = Math.max(2, width);
        invalidate();
    }

    public void setBarCount(int count) {
        count = Math.max(4, Math.min(64, count));
        this.barCount = count;
        barHeights = new float[barCount];
        targetHeights = new float[barCount];
        peakHeights = new float[barCount];
        invalidate();
    }

    public void setMode(int mode) {
        this.mode = mode;
        invalidate();
    }

    private int shiftColor(int color, float factor) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[0] = (hsv[0] + 35) % 360;
        hsv[1] = Math.min(1f, hsv[1] * 1.1f);
        hsv[2] = Math.max(0f, hsv[2] * factor);
        return Color.HSVToColor(hsv);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopAnimation();
    }
}

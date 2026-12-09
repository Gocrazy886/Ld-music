package com.example.ldmusic.view;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.PathInterpolator;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 开屏动画：白底，图标先完整呈现，随即被切成十几块不规则碎片飞散出去，
 * 停顿一下再平滑飞回原位拼合，收尾时整图上屏保证没有缝。
 */
public class ShatterLogoView extends View {

    private static final long DURATION_MS = 2200L;

    private static final float T_BREAK_START = 0.06f;   // 开始碎裂
    private static final float T_BREAK_END = 0.34f;     // 完全散开
    private static final float T_JOIN_START = 0.55f;    // 开始回收
    private static final float T_JOIN_END = 0.92f;      // 拼合完成

    private static final class Shard {
        RectF rect;          // 这块碎片在原图上的区域
        float pivotX;
        float pivotY;
        float dirX;
        float dirY;
        float distance;
        float rotation;
        float delay;
    }

    private final List<Shard> shards = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF destRect = new RectF();
    private final RectF clipRect = new RectF();

    private Bitmap logo;
    private float progress;
    private float side;
    private float centerX;
    private float centerY;
    private boolean ready;

    private ValueAnimator animator;
    private Runnable onFinished;

    public ShatterLogoView(Context context) {
        this(context, null);
    }

    public ShatterLogoView(Context context, AttributeSet attrs) {
        super(context, attrs);
        logo = BitmapFactory.decodeResource(getResources(), com.example.ldmusic.R.drawable.logo_note);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void setOnFinishedListener(Runnable r) {
        onFinished = r;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        buildShards(w, h);
    }

    private void buildShards(int w, int h) {
        shards.clear();
        if (logo == null || w <= 0 || h <= 0) return;

        float density = getResources().getDisplayMetrics().density;
        side = Math.min(w, h) * 0.56f;
        side = Math.min(side, 320 * density);
        centerX = w / 2f;
        centerY = h / 2f;

        destRect.set(centerX - side / 2f, centerY - side / 2f,
                centerX + side / 2f, centerY + side / 2f);

        // 4×5 的粗网格：块大、碎得开但不至于看不清图标轮廓
        int cols = 4;
        int rows = 5;
        float cellW = side / cols;
        float cellH = side / rows;

        Random random = new Random(20261209L);

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                RectF cell = new RectF(
                        destRect.left + c * cellW,
                        destRect.top + r * cellH,
                        destRect.left + (c + 1) * cellW,
                        destRect.top + (r + 1) * cellH);

                Shard shard = new Shard();
                shard.rect = cell;
                shard.pivotX = cell.centerX();
                shard.pivotY = cell.centerY();

                float vx = shard.pivotX - centerX;
                float vy = shard.pivotY - centerY;
                float len = (float) Math.sqrt(vx * vx + vy * vy);
                if (len < 1f) {
                    vx = 0f;
                    vy = -1f;
                    len = 1f;
                }
                shard.dirX = vx / len;
                shard.dirY = vy / len;

                float normDist = Math.min(1f, len / (side * 0.5f));
                shard.distance = side * (0.10f + 0.20f * normDist) * (0.9f + random.nextFloat() * 0.3f);
                shard.rotation = (random.nextFloat() * 2f - 1f) * 12f;
                shard.delay = random.nextFloat() * 0.08f;

                shards.add(shard);
            }
        }

        ready = true;
    }

    public void start() {
        if (animator != null && animator.isRunning()) return;
        progress = 0f;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(DURATION_MS);
        animator.setInterpolator(new PathInterpolator(0.2f, 0f, 0.2f, 1f));
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (onFinished != null) onFinished.run();
            }
        });
        animator.start();
        invalidate();
    }

    public void stop() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stop();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(Color.WHITE);
        if (!ready || logo == null || shards.isEmpty()) return;

        // 首帧与末帧直接整图上屏：保证「完整 - 碎裂 - 完整」没有残缝
        if (progress <= 0.001f || progress >= T_JOIN_END) {
            canvas.drawBitmap(logo, null, destRect, paint);
            return;
        }

        float breakP = clamp01((progress - T_BREAK_START) / (T_BREAK_END - T_BREAK_START));
        float joinP = clamp01((progress - T_JOIN_START) / (T_JOIN_END - T_JOIN_START));

        for (Shard shard : shards) {
            float outP = stagger(breakP, shard.delay);
            float inP = stagger(joinP, shard.delay * 0.8f);

            // 0 = 原位，1 = 最远；回收阶段又从 1 平滑回到 0
            float amount = easeOutCubic(outP) * (1f - easeInOutCubic(inP));

            float dx = shard.dirX * shard.distance * amount;
            float dy = shard.dirY * shard.distance * amount;
            float rotation = shard.rotation * amount;

            canvas.save();
            canvas.translate(dx, dy);
            canvas.translate(shard.pivotX, shard.pivotY);
            canvas.rotate(rotation);
            canvas.translate(-shard.pivotX, -shard.pivotY);

            // 每块向外多裁 1.2px，拼合时相邻碎片轻微重叠，不会露白线
            clipRect.set(shard.rect);
            clipRect.inset(-1.2f, -1.2f);
            canvas.clipRect(clipRect);
            canvas.drawBitmap(logo, null, destRect, paint);
            canvas.restore();
        }
    }

    private static float stagger(float t, float delay) {
        if (t <= 0f) return 0f;
        float span = 1f - delay;
        if (span <= 0.0001f) return 1f;
        return clamp01((t - delay) / span);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private static float easeOutCubic(float t) {
        float p = 1f - t;
        return 1f - p * p * p;
    }

    private static float easeInOutCubic(float t) {
        return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3f) / 2f;
    }
}

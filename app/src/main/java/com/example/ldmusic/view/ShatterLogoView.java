package com.example.ldmusic.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 开屏动画：白底上的音符图标先整体浮现，随即碎成不规则碎片飞散，
 * 再沿着带一点回弹的曲线飞回原位重新拼合。
 */
public class ShatterLogoView extends View {

    private static final long DURATION_MS = 1500L;

    private static final float T_APPEAR = 0.08f;   // 整体浮现结束
    private static final float T_BREAK = 0.42f;    // 完全碎裂
    private static final float T_HOLD = 0.52f;     // 碎片停留
    private static final float T_JOIN = 0.96f;     // 重新拼合

    private static final class Shard {
        Path path;
        float pivotX;
        float pivotY;
        float dirX;
        float dirY;
        float distance;
        float rotation;
        float delay;
    }

    private final List<Shard> shards = new ArrayList<>();
    private final Paint alphaPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF destRect = new RectF();
    private final DecelerateInterpolator appearInterpolator = new DecelerateInterpolator(1.6f);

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
        side = Math.min(w, h) * 0.46f;
        side = Math.min(side, 320 * density);
        centerX = w / 2f;
        centerY = h / 2f;

        destRect.set(centerX - side / 2f, centerY - side / 2f,
                centerX + side / 2f, centerY + side / 2f);

        Random random = new Random(20261209L);
        int cols = 6;
        int rows = 6;
        float cell = side / cols;

        // 先抖动网格顶点，相邻碎片共用顶点，拼回时才不会出现缝
        float[][] gx = new float[rows + 1][cols + 1];
        float[][] gy = new float[rows + 1][cols + 1];
        float jitter = cell * 0.07f;
        for (int r = 0; r <= rows; r++) {
            for (int c = 0; c <= cols; c++) {
                float baseX = destRect.left + c * cell;
                float baseY = destRect.top + r * cell;
                boolean onEdge = r == 0 || c == 0 || r == rows || c == cols;
                float ox = onEdge ? 0f : (random.nextFloat() - 0.5f) * jitter;
                float oy = onEdge ? 0f : (random.nextFloat() - 0.5f) * jitter;
                gx[r][c] = baseX + ox;
                gy[r][c] = baseY + oy;
            }
        }

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                boolean flip = ((r + c) & 1) == 0;
                if (flip) {
                    addShard(gx[r][c], gy[r][c],
                            gx[r][c + 1], gy[r][c + 1],
                            gx[r + 1][c], gy[r + 1][c], random);
                } else {
                    addShard(gx[r][c + 1], gy[r][c + 1],
                            gx[r + 1][c + 1], gy[r + 1][c + 1],
                            gx[r + 1][c], gy[r + 1][c], random);
                }
            }
        }

        ready = true;
    }

    private void addShard(float x0, float y0, float x1, float y1,
                          float x2, float y2, Random random) {
        float pvx = (x0 + x1 + x2) / 3f;
        float pvy = (y0 + y1 + y2) / 3f;

        // 碎片沿质心向外扩 1px，飞回原位时相邻碎片轻微重叠，不会露出白缝
        float grow = 1.0f;
        x0 = pvx + (x0 - pvx) * (1f + grow / Math.max(1f, Math.abs(x0 - pvx)));
        y0 = pvy + (y0 - pvy) * (1f + grow / Math.max(1f, Math.abs(y0 - pvy)));
        x1 = pvx + (x1 - pvx) * (1f + grow / Math.max(1f, Math.abs(x1 - pvx)));
        y1 = pvy + (y1 - pvy) * (1f + grow / Math.max(1f, Math.abs(y1 - pvy)));
        x2 = pvx + (x2 - pvx) * (1f + grow / Math.max(1f, Math.abs(x2 - pvx)));
        y2 = pvy + (y2 - pvy) * (1f + grow / Math.max(1f, Math.abs(y2 - pvy)));

        Path path = new Path();
        path.moveTo(x0, y0);
        path.lineTo(x1, y1);
        path.lineTo(x2, y2);
        path.close();

        Shard shard = new Shard();
        shard.path = path;
        shard.pivotX = (x0 + x1 + x2) / 3f;
        shard.pivotY = (y0 + y1 + y2) / 3f;

        float vx = shard.pivotX - centerX;
        float vy = shard.pivotY - centerY;
        float len = (float) Math.sqrt(vx * vx + vy * vy);
        if (len < 1f) {
            vx = random.nextFloat() - 0.5f;
            vy = random.nextFloat() - 0.5f;
            len = (float) Math.sqrt(vx * vx + vy * vy);
        }
        shard.dirX = vx / len;
        shard.dirY = vy / len;

        // 越靠外的碎片飞得越远
        float normDist = Math.min(1f, len / (side * 0.5f));
        shard.distance = side * (0.16f + 0.22f * normDist) * (0.85f + random.nextFloat() * 0.35f);
        shard.rotation = (random.nextFloat() * 2f - 1f) * 26f;
        shard.delay = random.nextFloat() * 0.07f;

        shards.add(shard);
    }

    public void start() {
        if (animator != null && animator.isRunning()) return;
        progress = 0f;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(DURATION_MS);
        animator.setInterpolator(new PathInterpolator(0.22f, 0.6f, 0.3f, 1f));
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (onFinished != null) onFinished.run();
            }
        });
        animator.start();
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

        // 动画最后一帧直接整图上屏，保证收尾干净无接缝
        if (progress >= 0.999f) {
            alphaPaint.setAlpha(255);
            canvas.drawBitmap(logo, null, destRect, alphaPaint);
            return;
        }

        // 1. 整体浮现
        float appear = clamp01(progress / T_APPEAR);
        float globalAlpha = appear;
        float globalScale = 0.92f + 0.08f * appearInterpolator.getInterpolation(appear);

        // 2. 碎裂 / 停留 / 拼回
        float scatterProgress = clamp01((progress - T_APPEAR) / (T_BREAK - T_APPEAR));
        float joinProgress = clamp01((progress - T_HOLD) / (T_JOIN - T_HOLD));

        alphaPaint.setAlpha((int) (255 * globalAlpha));

        for (Shard shard : shards) {
            float scatter = interpolate(scatterProgress, shard.delay);
            float join = interpolate(joinProgress, shard.delay * 0.6f);

            float amount = easeOutQuint(scatter) * (1f - easeOutBack(join));
            float dx = shard.dirX * shard.distance * amount;
            float dy = shard.dirY * shard.distance * amount;
            float rotation = shard.rotation * amount;
            float scale = 1f - 0.05f * Math.min(1f, Math.abs(amount));

            canvas.save();
            canvas.translate(centerX, centerY);
            canvas.scale(globalScale, globalScale);
            canvas.translate(-centerX, -centerY);

            canvas.translate(dx, dy);
            canvas.translate(shard.pivotX, shard.pivotY);
            canvas.rotate(rotation);
            canvas.scale(scale, scale);
            canvas.translate(-shard.pivotX, -shard.pivotY);

            canvas.clipPath(shard.path);
            canvas.drawBitmap(logo, null, destRect, alphaPaint);
            canvas.restore();
        }
    }

    private static float interpolate(float t, float delay) {
        if (t <= 0f) return 0f;
        float span = 1f - delay;
        if (span <= 0.0001f) return 1f;
        return clamp01((t - delay) / span);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private static float easeOutQuint(float t) {
        float p = 1f - t;
        return 1f - p * p * p * p * p;
    }

    /** 带一点回弹的收尾：会略微冲过头再落回原位 */
    private static float easeOutBack(float t) {
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float p = t - 1f;
        return 1f + c3 * p * p * p + c1 * p * p;
    }
}

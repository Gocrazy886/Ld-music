package com.example.ldmusic.view;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * Telegram 式换肤过渡：切换主题时把"旧界面截图"盖在最上层，
 * 从按钮位置开一个不断扩大的圆孔，孔里露出已经换好色的真实界面，
 * 效果就是新主题从点击点向外扩散的一圈涟漪。
 *
 * 实现说明：Canvas 无法直接"裁掉圆内"，所以先构造 矩形 - 圆 的差集路径，
 * 再用它做剪裁绘制旧截图；圆孔半径由外部 ValueAnimator 驱动。
 * 该 View 不可点击，触摸事件全部落到下面的真实界面上。
 */
public class ThemeRevealOverlay extends View {

    private final Bitmap snapshot;
    private final float cx;
    private final float cy;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final Path circlePath = new Path();
    private float radius = 0f;

    public ThemeRevealOverlay(Context context, Bitmap snapshot, float cx, float cy) {
        super(context);
        this.snapshot = snapshot;
        this.cx = cx;
        this.cy = cy;
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void setRadius(float radius) {
        this.radius = radius;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (snapshot == null || snapshot.isRecycled()) return;
        if (radius <= 0f) {
            // 圆孔还没张开：整屏旧截图
            canvas.drawBitmap(snapshot, 0, 0, paint);
            return;
        }
        clipPath.reset();
        clipPath.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW);
        circlePath.reset();
        circlePath.addCircle(cx, cy, radius, Path.Direction.CW);
        clipPath.op(circlePath, Path.Op.DIFFERENCE);

        canvas.save();
        canvas.clipPath(clipPath);
        canvas.drawBitmap(snapshot, 0, 0, paint);
        canvas.restore();
    }
}

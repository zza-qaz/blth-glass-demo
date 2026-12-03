package com.blth.glassdemo;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/**
 * 背景层：纯色底之上，徐静雨图片多车道漂移（圆角裁切 + 旋转 + 缓慢上浮）。
 */
public class FloatingBg extends View {

    private static final int[] RES = {
            R.drawable.avatar, R.drawable.bg1, R.drawable.bg2,
            R.drawable.bg3, R.drawable.bg4, R.drawable.bg5
    };
    private static final float[] X0 = {0.04f, 0.74f, 0.16f, 0.80f, 0.44f, 0.62f};
    private static final float[] SIZE = {122f, 96f, 142f, 84f, 112f, 92f};
    private static final float[] SPEED = {10f, 14f, 8f, 12f, 7f, 15f};
    private static final float[] SWING = {26f, 34f, 20f, 30f, 24f, 18f};
    private static final float[] ROT = {-7f, 6f, -4f, 8f, 5f, -6f};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Bitmap[] bmps = new Bitmap[RES.length];
    private final RectF dst = new RectF();
    private final RectF shadow = new RectF();
    private final Path clip = new Path();
    private final float density;

    public FloatingBg(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        for (int i = 0; i < RES.length; i++) {
            bmps[i] = BitmapFactory.decodeResource(c.getResources(), RES[i]);
        }
        paint.setAlpha(80);
        frame.setStyle(Paint.Style.STROKE);
        frame.setStrokeWidth(Math.max(1f, density));
        frame.setColor(0x33FFFFFF);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getWidth() == 0 || getHeight() == 0) return;
        float t = SystemClock.uptimeMillis() / 1000f;
        float r = 18f * density;

        for (int i = 0; i < RES.length; i++) {
            Bitmap b = bmps[i];
            if (b == null) continue;
            float size = SIZE[i] * density;
            float span = getHeight() + size * 2f;
            float y = getHeight() + size - ((t * SPEED[i] * density + i * 150f * density) % span);
            float x = X0[i] * getWidth() + (float) Math.sin(t * 0.35f + i) * SWING[i] * density;

            dst.set(x, y, x + size, y + size);
            float angle = ROT[i] + (float) Math.sin(t * 0.5f + i) * 2f;

            // 卡片投影（同尺寸略偏移）
            shadow.set(dst);
            shadow.offset(0, 10 * density);
            canvas.drawRoundRect(shadow, r, r, softShadow());

            canvas.save();
            canvas.rotate(angle, dst.centerX(), dst.centerY());
            clip.reset();
            clip.addRoundRect(dst, r, r, Path.Direction.CW);
            canvas.clipPath(clip);
            canvas.drawBitmap(b, null, dst, paint);
            canvas.restore();

            // 玻璃描边
            canvas.save();
            canvas.rotate(angle, dst.centerX(), dst.centerY());
            canvas.drawRoundRect(dst, r, r, frame);
            canvas.restore();
        }
        postInvalidateDelayed(16);
    }

    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Paint softShadow() {
        shadowPaint.setColor(0x33000000);
        shadowPaint.setStyle(Paint.Style.FILL);
        return shadowPaint;
    }
}

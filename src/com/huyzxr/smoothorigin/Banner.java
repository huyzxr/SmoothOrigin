package com.huyzxr.smoothorigin;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Background of the status card: a colour gradient, with the smooth curve of the app icon when all is well. */
final class Banner extends Drawable {
    private static final int LINES = 6;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path outline = new Path();
    private final Path curve = new Path();
    private final int light;
    private final int dark;
    private final boolean curved;
    private float radius;
    private final float unit;

    /** The dark end is at the bottom left, where the text is. */
    Banner(int light, int dark, boolean curved, float radius, float unit) {
        this.light = light;
        this.dark = dark;
        this.curved = curved;
        this.radius = radius;
        this.unit = unit;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(0xFFFFFFFF);
    }

    /** The intro starts with square corners and rounds them on the way. */
    void round(float corner) {
        if (corner != radius) {
            radius = corner;
            onBoundsChange(getBounds());
        }
    }

    @Override
    protected void onBoundsChange(Rect box) {
        float width = box.width();
        float height = box.height();
        fill.setShader(new LinearGradient(width, 0, width * 0.25f, height, light, dark, Shader.TileMode.CLAMP));
        outline.reset();
        outline.addRoundRect(0, 0, width, height, radius, radius, Path.Direction.CW);
        curve.reset();
        curve.moveTo(width * 0.57f, height * 1.08f);
        curve.cubicTo(width * 0.75f, height * 1.04f, width * 0.73f, height * 0.24f, width * 0.86f, height * 0.24f);
        curve.cubicTo(width * 0.94f, height * 0.24f, width * 0.95f, height * 0.54f, width * 1.08f, height * 0.44f);
    }

    @Override
    public void draw(Canvas canvas) {
        int saved = canvas.save();
        canvas.translate(getBounds().left, getBounds().top);
        canvas.drawPath(outline, fill);
        canvas.clipPath(outline);
        for (int i = 0; curved && i < LINES; i++) {
            stroke.setStrokeWidth(unit * (i == 0 ? 3f : 1.5f));
            stroke.setAlpha(i == 0 ? 150 : 70 - i * 10);
            canvas.drawPath(curve, stroke);
            canvas.translate(unit * 5, unit * 11);
        }
        canvas.restoreToCount(saved);
    }

    @Override
    public void setAlpha(int alpha) {
        fill.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        fill.setColorFilter(filter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}

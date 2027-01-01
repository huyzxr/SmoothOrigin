package com.huyzxr.smoothorigin;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * Lies over the page when the app is started: the icon draws itself, the name slides out, the icon grows over the
 * whole screen and then shrinks into the status card. A tap ends it at once.
 */
@SuppressLint("ViewConstructor")
final class Intro extends View {
    interface Listener {
        /** The colour starts to shrink into the card: the page becomes visible. */
        void landing();

        /** The intro is gone. It was cut short by a tap or by leaving the app. */
        void done(boolean cutShort);
    }

    /** Also the background of the window, so that nothing flashes before the first picture. */
    static final int BACKGROUND = 0xFF0B0E1C;
    private static final int ICON = 0xFF0EA5E9;

    private static final int BUILD = 1100;
    private static final int WORD = 700;
    private static final int HOLD = 450;
    private static final int ZOOM = 650;
    private static final int MORPH = 750;
    private static final int WORD_AT = BUILD;
    private static final int ZOOM_AT = WORD_AT + WORD + HOLD;
    private static final int MORPH_AT = ZOOM_AT + ZOOM;
    private static final int END = MORPH_AT + MORPH;

    /** The icon is described on a field of this size, with its square from 6 to 102. */
    private static final float FIELD = 108;
    private static final float SQUARE = 96;
    /** How round the shape is: how far the bend of the icon reaches along a side, and how tight it is drawn. */
    private static final float ICON_BEND = 0.86f;
    private static final float ICON_PULL = 0.24f;
    /** With a bend over the whole side this draws a circle. */
    private static final float CIRCLE_PULL = 0.448f;
    /** The colour starts to shrink with corners this round, so large that they come into view softly. */
    private static final float FIRST_CORNER = 150;

    private static final Interpolator POP = new OvershootInterpolator(1.3f);
    private static final Interpolator OUT = new DecelerateInterpolator(1.6f);
    private static final Interpolator GLIDE = new PathInterpolator(0.45f, 0, 0.2f, 1);
    private static final Interpolator GROW = new PathInterpolator(0.55f, 0, 0.35f, 1);

    private final View card;
    private final Supplier<Banner> looks;
    private Banner cardLook;
    private final Listener listener;
    private final String name = "SmoothOrigin";
    private final String slogan;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint title = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private final Path curve = new Path();
    private final Path part = new Path();
    private final PathMeasure measure;
    private final RectF box = new RectF();
    private final Rect cardBox = new Rect();
    private final int[] here = new int[2];
    private final int[] there = new int[2];
    private final float density;
    private final float cardRadius;

    private final ValueAnimator clock = ValueAnimator.ofFloat(0, END);
    private float now;
    private boolean landed;
    private boolean over;
    private boolean cut;

    Intro(Context context, View card, Supplier<Banner> looks, float cardRadius, String slogan, Listener listener) {
        super(context);
        this.card = card;
        this.looks = looks;
        this.cardRadius = cardRadius;
        this.listener = listener;
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        density = metrics.density;
        this.slogan = slogan.toUpperCase(Locale.getDefault());

        title.setColor(0xFFFFFFFF);
        title.setTypeface(Typeface.create(Typeface.DEFAULT, Look.BOLD, false));
        title.setTextSize(32 * density);
        small.setColor(0xFF97A3B6);
        small.setTypeface(Typeface.create(Typeface.DEFAULT, Look.MEDIUM, false));
        small.setLetterSpacing(0.22f);
        small.setTextSize(11 * density);
        small.setTextAlign(Paint.Align.CENTER);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeWidth(6.5f);
        line.setColor(0xFFFFFFFF);
        curve.moveTo(26, 72);
        curve.cubicTo(36, 72, 38, 34, 54, 34);
        curve.cubicTo(66, 34, 68, 54, 82, 42);
        measure = new PathMeasure(curve, false);

        clock.setDuration(END);
        clock.setInterpolator(new LinearInterpolator());
        clock.addUpdateListener(animator -> {
            now = (float) animator.getAnimatedValue();
            if (!landed && now >= MORPH_AT) {
                landed = true;
                listener.landing();
            }
            invalidate();
        });
        clock.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                leave();
            }
        });
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        glow.setShader(new RadialGradient(0, 0, 170 * density, 0x550EA5E9, 0x000EA5E9, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // Not at once: the time the first picture takes would be missing from the start.
        postOnAnimation(() -> {
            if (!over) {
                clock.start();
            }
        });
    }

    @Override
    @SuppressLint("ClickableViewAccessibility")
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            cutShort();
        }
        return true;
    }

    void cutShort() {
        if (over) {
            return;
        }
        cut = true;
        clock.cancel();
        leave();
    }

    private void leave() {
        if (over) {
            return;
        }
        over = true;
        ViewGroup parent = (ViewGroup) getParent();
        if (parent != null) {
            parent.removeView(this);
        }
        listener.done(cut);
    }

    /** How far the piece from start to start + length has got, from 0 to 1. */
    private float at(float start, float length) {
        return Math.max(0, Math.min(1, (now - start) / length));
    }

    private static float between(float from, float to, float part) {
        return from + (to - from) * part;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();
        if (now >= MORPH_AT) {
            drawMorph(canvas, width, height);
            return;
        }
        canvas.drawColor(BACKGROUND);

        float slide = GLIDE.getInterpolation(at(WORD_AT, WORD));
        float grow = GROW.getInterpolation(at(ZOOM_AT, ZOOM));
        float words = 1 - Math.min(1, at(ZOOM_AT, ZOOM) * 2.5f);

        // Icon and name together are centred; long names are made smaller to fit.
        float size = 72 * density;
        float gap = 12 * density;
        float nameWidth = title.measureText(name);
        float fit = Math.min(1, (width - 40 * density) / (size + gap + nameWidth));
        size *= fit;
        gap *= fit;
        float left = (width - size - gap - nameWidth * fit) / 2;
        float iconX = between(width / 2, left + size / 2, slide);
        float middle = height * 0.46f;

        float pop = POP.getInterpolation(at(0, 650));
        float x = between(iconX, width / 2, grow);
        float y = between(middle, height / 2, grow);

        glow.setAlpha(Math.round(255 * OUT.getInterpolation(at(100, 700)) * (1 - grow)));
        canvas.save();
        canvas.translate(x, y);
        canvas.drawCircle(0, 0, 170 * density, glow);
        canvas.restore();

        // The name comes only when the icon has made room for it.
        float shown = OUT.getInterpolation(at(WORD_AT + WORD * 0.35f, WORD * 0.65f)) * words;
        if (shown > 0) {
            canvas.save();
            canvas.translate(left + size + gap + (1 - shown) * 22 * density, middle);
            canvas.scale(fit, fit);
            title.setAlpha(Math.round(255 * shown));
            canvas.drawText(name, 0, -(title.ascent() + title.descent()) / 2, title);
            canvas.restore();

            float all = small.measureText(slogan);
            float smaller = Math.min(1, (width - 48 * density) / all);
            canvas.save();
            canvas.translate(width / 2, middle + size / 2 + 34 * density + (1 - shown) * 14 * density);
            canvas.scale(smaller, smaller);
            small.setAlpha(Math.round(255 * shown));
            canvas.drawText(slogan, 0, 0, small);
            canvas.restore();
        }

        // The icon turns into a circle and grows until it reaches the corners of the screen.
        float start = size * SQUARE / FIELD / 2;
        float half = between(start, (float) Math.hypot(width, height) / 2 + 2, grow) * pop;
        float round = Math.min(1, grow * 2.5f);
        fill.setColor(ICON);
        soft(x, y, half, half * between(ICON_BEND, 1, round), between(ICON_PULL, CIRCLE_PULL, round));
        canvas.drawPath(shape, fill);

        // The drawing stays while the icon is still small enough to be read.
        float inside = 1 - Math.min(1, grow * 1.5f);
        if (inside > 0 && pop > 0) {
            canvas.save();
            // It grows only a little while the shape runs away from it.
            float scale = size / FIELD * pop * between(1, 2.2f, grow);
            canvas.translate(x, y);
            canvas.scale(scale, scale);
            canvas.translate(-FIELD / 2, -FIELD / 2);
            drawInside(canvas, inside);
            canvas.restore();
        }
    }

    /** A square whose corners run smoothly into its sides: bend is their length, pull how tight they are. */
    private void soft(float x, float y, float half, float bend, float pull) {
        float l = x - half;
        float t = y - half;
        float r = x + half;
        float b = y + half;
        float c = bend * pull;
        shape.rewind();
        shape.moveTo(l + bend, t);
        shape.lineTo(r - bend, t);
        shape.cubicTo(r - c, t, r, t + c, r, t + bend);
        shape.lineTo(r, b - bend);
        shape.cubicTo(r, b - c, r - c, b, r - bend, b);
        shape.lineTo(l + bend, b);
        shape.cubicTo(l + c, b, l, b - c, l, b - bend);
        shape.lineTo(l, t + bend);
        shape.cubicTo(l, t + c, l + c, t, l + bend, t);
        shape.close();
    }

    /** The panel rises, then the curve is drawn and the dot jumps onto its end. */
    private void drawInside(Canvas canvas, float alpha) {
        float panel = OUT.getInterpolation(at(220, 450));
        fill.setColor(0xFFFFFFFF);
        fill.setAlpha(Math.round(56 * panel * alpha));
        float down = (1 - panel) * 14;
        canvas.drawRoundRect(20, 30 + down, 88, 78 + down, 17, 17, fill);

        float drawn = GLIDE.getInterpolation(at(330, 700));
        if (drawn > 0) {
            part.rewind();
            measure.getSegment(0, measure.getLength() * drawn, part, true);
            line.setAlpha(Math.round(255 * alpha));
            canvas.drawPath(part, line);
        }
        float dot = POP.getInterpolation(at(860, 240));
        if (dot > 0) {
            fill.setColor(0xFFFFFFFF);
            fill.setAlpha(Math.round(255 * alpha));
            canvas.drawCircle(82, 42, 6 * dot, fill);
        }
    }

    /** The colour that covers the screen becomes the status card, and the page shows around it. */
    private void drawMorph(Canvas canvas, float width, float height) {
        float t = at(MORPH_AT, MORPH);
        float shrink = GLIDE.getInterpolation(t);
        fill.setColor(BACKGROUND);
        fill.setAlpha(Math.round(255 * (1 - Math.min(1, t * 2.2f))));
        canvas.drawRect(0, 0, width, height, fill);

        card.getLocationInWindow(there);
        getLocationInWindow(here);
        float x = there[0] - here[0];
        // The card may still be rising with the rest of the page; the colour goes where it will stay.
        float y = there[1] - here[1] - card.getTranslationY();
        // At first the shape is a little larger than the screen, so its round corners are outside.
        float over = FIRST_CORNER * density * 0.3f;
        box.set(between(-over, x, shrink), between(-over, y, shrink),
                between(width + over, x + card.getWidth(), shrink),
                between(height + over, y + card.getHeight(), shrink));
        float corner = between(FIRST_CORNER * density, cardRadius, shrink);
        box.round(cardBox);
        if (cardLook == null) {
            cardLook = looks.get();
        }
        cardLook.round(corner);
        cardLook.setBounds(cardBox);
        cardLook.draw(canvas);
        fill.setColor(ICON);
        fill.setAlpha(Math.round(255 * (1 - shrink)));
        canvas.drawRoundRect(box, corner, corner, fill);
    }
}

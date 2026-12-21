package com.huyzxr.smoothorigin;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Custom iOS 26 Liquid Glass UI components (zero external dependencies).
 */
public final class LiquidGlassUi {

    private LiquidGlassUi() {}

    public static int dp(Context ctx, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, ctx.getResources().getDisplayMetrics()));
    }

    /**
     * Ambient mesh-gradient background that gives translucent Liquid Glass cards
     * realistic color diffusion and specular refraction.
     */
    public static final class AmbientMeshDrawable extends Drawable {
        private final boolean mDark;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public AmbientMeshDrawable(boolean dark) {
            mDark = dark;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float w = b.width();
            float h = b.height();
            if (w <= 0 || h <= 0) return;

            // Base vertical gradient
            mPaint.setShader(new LinearGradient(
                    0, 0, w, h,
                    mDark ? new int[]{0xFF050811, 0xFF08101E, 0xFF060B16}
                          : new int[]{0xFFEAF3FF, 0xFFF2F6FC, 0xFFE8EEFA},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRect(b, mPaint);

            // Top-left cyan/sky orb
            drawOrb(canvas, w * 0.14f, h * 0.08f, Math.max(w, h) * 0.52f,
                    mDark ? 0x520EA5E9 : 0x5538BDF8);

            // Mid-right indigo/violet orb
            drawOrb(canvas, w * 0.92f, h * 0.34f, Math.max(w, h) * 0.50f,
                    mDark ? 0x486366F1 : 0x44818CF8);

            // Lower-left aqua/mint orb
            drawOrb(canvas, w * 0.12f, h * 0.72f, Math.max(w, h) * 0.48f,
                    mDark ? 0x3A14B8A6 : 0x3A2DD4BF);

            // Bottom-right electric blue orb
            drawOrb(canvas, w * 0.85f, h * 0.94f, Math.max(w, h) * 0.45f,
                    mDark ? 0x420284C7 : 0x3C60A5FA);

            mPaint.setShader(null);
        }

        private void drawOrb(Canvas canvas, float cx, float cy, float radius, int centerColor) {
            mPaint.setShader(new RadialGradient(
                    cx, cy, radius,
                    new int[]{centerColor, centerColor & 0x00FFFFFF},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, radius, mPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /**
     * Multi-layer iOS Liquid Glass card / pill surface with specular top sheen and luminous rim.
     */
    public static final class GlassSurfaceDrawable extends Drawable {
        private final float mRadius;
        private final boolean mDark;
        private final int mTintColor;
        private final boolean mProminent;
        private final Paint mFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mSheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final float mStrokePx;

        public GlassSurfaceDrawable(Context ctx, float radiusDp, boolean dark, int tintColor, boolean prominent) {
            mRadius = dp(ctx, radiusDp);
            mDark = dark;
            mTintColor = tintColor;
            mProminent = prominent;
            mStrokePx = Math.max(1.5f, dp(ctx, 1f));
            mRimPaint.setStyle(Paint.Style.STROKE);
            mRimPaint.setStrokeWidth(mStrokePx);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;

            float inset = mStrokePx * 0.5f;
            mRect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);

            if (mProminent) {
                // Prominent luminous Liquid Blue button pill
                mFillPaint.setShader(new LinearGradient(
                        mRect.left, mRect.top, mRect.right, mRect.bottom,
                        new int[]{0xFF22B8FF, 0xFF0A84FF, 0xFF0066E6},
                        null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(mRect, mRadius, mRadius, mFillPaint);

                // Top specular glass highlight
                mSheenPaint.setShader(new LinearGradient(
                        0, mRect.top, 0, mRect.top + mRect.height() * 0.55f,
                        new int[]{0x58FFFFFF, 0x00FFFFFF},
                        null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(mRect, mRadius, mRadius, mSheenPaint);

                mRimPaint.setShader(new LinearGradient(
                        mRect.left, mRect.top, mRect.right, mRect.bottom,
                        new int[]{0xA0FFFFFF, 0x30FFFFFF, 0x60A5F3FC},
                        null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(mRect, mRadius, mRadius, mRimPaint);
            } else {
                // Frosted Liquid Glass surface
                if (mTintColor != 0) {
                    mFillPaint.setShader(null);
                    mFillPaint.setColor(mTintColor);
                } else {
                    mFillPaint.setShader(new LinearGradient(
                            mRect.left, mRect.top, mRect.right, mRect.bottom,
                            mDark ? new int[]{0x26FFFFFF, 0x16FFFFFF, 0x1CFFFFFF}
                                  : new int[]{0xCCFFFFFF, 0xA8FFFFFF, 0xC2FFFFFF},
                            null, Shader.TileMode.CLAMP));
                }
                canvas.drawRoundRect(mRect, mRadius, mRadius, mFillPaint);

                // Specular top sheen refraction
                mSheenPaint.setShader(new LinearGradient(
                        0, mRect.top, 0, mRect.top + Math.min(mRect.height() * 0.42f, mRadius * 2.4f),
                        mDark ? new int[]{0x22FFFFFF, 0x00FFFFFF}
                              : new int[]{0x66FFFFFF, 0x00FFFFFF},
                        null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(mRect, mRadius, mRadius, mSheenPaint);

                // Crisp angled specular glass rim
                mRimPaint.setShader(new LinearGradient(
                        mRect.left, mRect.top, mRect.right, mRect.bottom,
                        mDark ? new int[]{0x52FFFFFF, 0x18FFFFFF, 0x36FFFFFF}
                              : new int[]{0xEEFFFFFF, 0x70FFFFFF, 0xCCFFFFFF},
                        null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(mRect, mRadius, mRadius, mRimPaint);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Authentic iOS Liquid Glass Toggle Switch with smooth cubic-bezier animation.
     */
    public static final class IosGlassSwitch extends View {
        public interface OnCheckedChangeListener {
            void onCheckedChanged(IosGlassSwitch view, boolean isChecked);
        }

        private final boolean mDark;
        private boolean mChecked = false;
        private float mProgress = 0f;
        private ValueAnimator mAnim;
        private OnCheckedChangeListener mListener;

        private final Paint mTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mThumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mTrackRect = new RectF();
        private final int mWidthPx;
        private final int mHeightPx;

        public IosGlassSwitch(Context context, boolean dark) {
            super(context);
            mDark = dark;
            mWidthPx = dp(context, 54);
            mHeightPx = dp(context, 32);
            mRimPaint.setStyle(Paint.Style.STROKE);
            mRimPaint.setStrokeWidth(Math.max(1.2f, dp(context, 1)));
            setClickable(true);
            setFocusable(true);
            setOnClickListener(v -> toggle());
        }

        public void setOnCheckedChangeListener(OnCheckedChangeListener l) {
            mListener = l;
        }

        public boolean isChecked() {
            return mChecked;
        }

        public void setChecked(boolean checked, boolean animate) {
            if (mChecked == checked && !animate) {
                mProgress = checked ? 1f : 0f;
                invalidate();
                return;
            }
            mChecked = checked;
            if (mAnim != null) mAnim.cancel();
            if (animate) {
                mAnim = ValueAnimator.ofFloat(mProgress, checked ? 1f : 0f);
                mAnim.setDuration(230);
                mAnim.setInterpolator(new PathInterpolator(0.22f, 1f, 0.36f, 1f));
                mAnim.addUpdateListener(a -> {
                    mProgress = (Float) a.getAnimatedValue();
                    invalidate();
                });
                mAnim.start();
            } else {
                mProgress = checked ? 1f : 0f;
                invalidate();
            }
        }

        public void toggle() {
            setChecked(!mChecked, true);
            if (mListener != null) {
                mListener.onCheckedChanged(this, mChecked);
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(mWidthPx, mHeightPx);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float r = h * 0.5f;
            float stroke = mRimPaint.getStrokeWidth();
            mTrackRect.set(stroke, stroke, w - stroke, h - stroke);

            // Blend off translucent glass -> iOS vibrant green (#34C759)
            int offColor = mDark ? 0x2EFFFFFF : 0x280F172A;
            int onColor = 0xFF34C759;
            mTrackPaint.setColor(blendColor(offColor, onColor, mProgress));
            canvas.drawRoundRect(mTrackRect, r, r, mTrackPaint);

            // Specular rim
            mRimPaint.setColor(blendColor(mDark ? 0x38FFFFFF : 0x55FFFFFF, 0x66A7F3D0, mProgress));
            canvas.drawRoundRect(mTrackRect, r, r, mRimPaint);

            // Floating glass-white thumb
            float pad = dp(getContext(), 3f);
            float thumbR = (h - pad * 2f) * 0.5f;
            float startX = pad + thumbR;
            float endX = w - pad - thumbR;
            float cx = startX + (endX - startX) * mProgress;
            float cy = h * 0.5f;

            // Soft drop shadow
            mThumbPaint.setColor(0x30000000);
            canvas.drawCircle(cx, cy + dp(getContext(), 1.2f), thumbR, mThumbPaint);

            // Pure luminous thumb
            mThumbPaint.setColor(0xFFFFFFFF);
            canvas.drawCircle(cx, cy, thumbR, mThumbPaint);
        }

        private static int blendColor(int c1, int c2, float t) {
            int a = Math.round(Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * t);
            int r = Math.round(Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t);
            int g = Math.round(Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t);
            int b = Math.round(Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t);
            return Color.argb(a, r, g, b);
        }
    }

    /**
     * iOS Frosted Glass Segmented Control (for Blur Modes).
     */
    public static final class IosSegmentedControl extends LinearLayout {
        public interface OnSegmentSelectedListener {
            void onSelected(int index);
        }

        private final TextView[] mTabs;
        private final boolean mDark;
        private int mSelected = 0;
        private OnSegmentSelectedListener mListener;

        public IosSegmentedControl(Context ctx, String[] labels, boolean dark) {
            super(ctx);
            mDark = dark;
            setOrientation(HORIZONTAL);
            int pad = dp(ctx, 4);
            setPadding(pad, pad, pad, pad);
            setBackground(new GlassSurfaceDrawable(ctx, 18, dark,
                    dark ? 0x1EFFFFFF : 0x220F172A, false));

            mTabs = new TextView[labels.length];
            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                TextView tv = new TextView(ctx);
                tv.setText(labels[i]);
                tv.setGravity(Gravity.CENTER);
                tv.setSingleLine(true);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                tv.setPadding(dp(ctx, 8), dp(ctx, 10), dp(ctx, 8), dp(ctx, 10));
                tv.setOnClickListener(v -> {
                    setSelectedIndex(idx, true);
                });
                LayoutParams lp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
                addView(tv, lp);
                mTabs[i] = tv;
            }
            updateVisuals();
        }

        public void setOnSegmentSelectedListener(OnSegmentSelectedListener l) {
            mListener = l;
        }

        public void setSelectedIndex(int index, boolean notify) {
            if (index < 0 || index >= mTabs.length) return;
            boolean changed = (mSelected != index);
            mSelected = index;
            updateVisuals();
            if (notify && changed && mListener != null) {
                mListener.onSelected(index);
            }
        }

        private void updateVisuals() {
            Context ctx = getContext();
            for (int i = 0; i < mTabs.length; i++) {
                boolean active = (i == mSelected);
                TextView tv = mTabs[i];
                if (active) {
                    tv.setBackground(new GlassSurfaceDrawable(ctx, 14, mDark,
                            mDark ? 0x38FFFFFF : 0xEEFFFFFF, false));
                    tv.setTextColor(mDark ? 0xFFFFFFFF : 0xFF0F172A);
                    tv.setTypeface(Typeface.DEFAULT_BOLD);
                } else {
                    tv.setBackground(null);
                    tv.setTextColor(mDark ? 0xB8E2E8F0 : 0xFF475569);
                    tv.setTypeface(Typeface.DEFAULT);
                }
            }
        }
    }

    /**
     * Applies sleek iOS Liquid Glass styling to a SeekBar (thin translucent track + floating white thumb).
     */
    public static void styleIosSlider(SeekBar sb, Context ctx, boolean dark) {
        int trackH = dp(ctx, 5);
        int radius = dp(ctx, 3);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(dark ? 0x2EFFFFFF : 0x260F172A);
        bg.setCornerRadius(radius);
        bg.setSize(-1, trackH);

        GradientDrawable prog = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF38BDF8, 0xFF0A84FF});
        prog.setCornerRadius(radius);
        prog.setSize(-1, trackH);

        ClipDrawable clip = new ClipDrawable(prog, Gravity.LEFT, ClipDrawable.HORIZONTAL);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{bg, clip});
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.progress);
        sb.setProgressDrawable(ld);

        // Luminous floating glass pill/circle thumb
        int thumbSize = dp(ctx, 24);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(Color.WHITE);
        thumb.setSize(thumbSize, thumbSize);
        thumb.setStroke(dp(ctx, 1), dark ? 0x4438BDF8 : 0x330A84FF);
        sb.setThumb(thumb);
        sb.setThumbOffset(dp(ctx, 12));
        sb.setSplitTrack(false);
    }

    /**
     * Real-time GitHub Avatar + Profile loader (no stale HTTP cache).
     * Always queries live GitHub API/avatar endpoint with cache-busting timestamp so
     * updating the author's GitHub avatar reflects immediately on app launch/resume.
     */
    public static void loadRealtimeGithubProfile(
            final String username,
            final ImageView avatarView,
            final TextView nameView,
            final TextView bioView,
            final boolean dark) {
        final Handler main = new Handler(Looper.getMainLooper());

        // Set crisp initial placeholder circle with glass ring immediately
        avatarView.setImageBitmap(makeInitialAvatar(username, 160, dark));

        new Thread(() -> {
            String avatarUrl = null;
            String displayName = null;
            String bio = null;
            long bust = System.currentTimeMillis();

            // 1. Fetch live GitHub user metadata (real-time avatar_url, name, bio)
            HttpURLConnection conn = null;
            try {
                URL apiUrl = new URL("https://api.github.com/users/" + username);
                conn = (HttpURLConnection) apiUrl.openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setUseCaches(false);
                conn.setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate");
                conn.setRequestProperty("Pragma", "no-cache");
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "SmoothOrigin-Android");
                if (conn.getResponseCode() == 200) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    JSONObject obj = new JSONObject(sb.toString());
                    avatarUrl = obj.optString("avatar_url", null);
                    String n = obj.optString("name", "");
                    if (n != null && !n.trim().isEmpty() && !"null".equals(n)) displayName = n.trim();
                    String b = obj.optString("bio", "");
                    if (b != null && !b.trim().isEmpty() && !"null".equals(b)) bio = b.trim();
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }

            // Fallback direct GitHub avatar URL with cache-busting timestamp if API rate-limited
            if (avatarUrl == null || avatarUrl.isEmpty()) {
                avatarUrl = "https://github.com/" + username + ".png?size=240&t=" + bust;
            } else {
                avatarUrl = avatarUrl + (avatarUrl.contains("?") ? "&" : "?") + "s=240&t=" + bust;
            }

            // 2. Download live avatar image bytes (bypassing cache)
            Bitmap circleBmp = null;
            HttpURLConnection imgConn = null;
            try {
                URL u = new URL(avatarUrl);
                imgConn = (HttpURLConnection) u.openConnection();
                imgConn.setInstanceFollowRedirects(true);
                imgConn.setConnectTimeout(7000);
                imgConn.setReadTimeout(7000);
                imgConn.setUseCaches(false);
                imgConn.setRequestProperty("Cache-Control", "no-cache, no-store");
                imgConn.setRequestProperty("User-Agent", "SmoothOrigin-Android");
                if (imgConn.getResponseCode() == 200) {
                    InputStream is = imgConn.getInputStream();
                    Bitmap raw = BitmapFactory.decodeStream(is);
                    is.close();
                    if (raw != null) {
                        circleBmp = makeCircularAvatarWithRing(raw, 200);
                        raw.recycle();
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (imgConn != null) imgConn.disconnect();
            }

            final Bitmap finalBmp = circleBmp;
            final String finalName = displayName;
            final String finalBio = bio;
            main.post(() -> {
                if (finalBmp != null) {
                    avatarView.setImageBitmap(finalBmp);
                }
                if (finalName != null && nameView != null) {
                    nameView.setText(finalName + " (@" + username + ")");
                }
                if (finalBio != null && bioView != null) {
                    bioView.setText(finalBio);
                }
            });
        }, "SmoothOrigin-GitHubAvatar").start();
    }

    private static Bitmap makeInitialAvatar(String username, int size, boolean dark) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, size, size,
                new int[]{0xFF38BDF8, 0xFF6366F1}, null, Shader.TileMode.CLAMP));
        c.drawCircle(size * 0.5f, size * 0.5f, size * 0.46f, p);
        p.setShader(null);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size * 0.42f);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        String ch = (username != null && !username.isEmpty())
                ? username.substring(0, 1).toUpperCase() : "H";
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(ch, size * 0.5f, size * 0.5f - (fm.ascent + fm.descent) * 0.5f, p);

        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(size * 0.04f);
        ring.setColor(dark ? 0x88FFFFFF : 0xCCFFFFFF);
        c.drawCircle(size * 0.5f, size * 0.5f, size * 0.46f, ring);
        return out;
    }

    private static Bitmap makeCircularAvatarWithRing(Bitmap src, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float radius = size * 0.46f;

        BitmapShader shader = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        float scale = (radius * 2f) / Math.min(src.getWidth(), src.getHeight());
        float dx = (size - src.getWidth() * scale) * 0.5f;
        float dy = (size - src.getHeight() * scale) * 0.5f;
        m.setScale(scale, scale);
        m.postTranslate(dx, dy);
        shader.setLocalMatrix(m);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(shader);
        c.drawCircle(size * 0.5f, size * 0.5f, radius, p);

        // Luminous Liquid Glass rim around avatar
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(size * 0.035f);
        ring.setShader(new LinearGradient(0, 0, size, size,
                new int[]{0xDDFFFFFF, 0x8838BDF8, 0xCCFFFFFF}, null, Shader.TileMode.CLAMP));
        c.drawCircle(size * 0.5f, size * 0.5f, radius, ring);
        return out;
    }
}

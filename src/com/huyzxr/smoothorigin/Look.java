package com.huyzxr.smoothorigin;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The colours, and the small pieces every card is made of. Sizes are in dp and sp. */
final class Look {
    static final int NORMAL = 400;
    static final int MEDIUM = 500;
    static final int BOLD = 700;

    final Context context;
    final int background;
    final int surface;
    final int raised;
    final int line;
    final int strong;
    final int soft;
    final int accent;

    private final float density;

    Look(Context base, boolean dark) {
        context = new ContextThemeWrapper(base, dark
                ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        density = base.getResources().getDisplayMetrics().density;
        background = dark ? 0xFF0B0E14 : 0xFFF2F4F9;
        surface = dark ? 0xFF161A22 : 0xFFFFFFFF;
        raised = dark ? 0xFF222834 : 0xFFEEF2F8;
        line = dark ? 0xFF242A36 : 0xFFE9EDF4;
        strong = dark ? 0xFFF3F6FB : 0xFF10172A;
        soft = dark ? 0xFF97A3B6 : 0xFF616D84;
        accent = dark ? 0xFF4CC2FF : 0xFF0A72C4;
    }

    int dp(float value) {
        return Math.round(value * density);
    }

    LinearLayout column() {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    /** From left to right; the wide view takes all the room the others leave. */
    LinearLayout row(View wide, View... all) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (View view : all) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) view.getLayoutParams();
            if (params == null) {
                params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            }
            if (view == wide) {
                params.width = 0;
                params.weight = 1;
            }
            if (row.getChildCount() > 0) {
                params.leftMargin = dp(14);
            }
            row.addView(view, params);
        }
        return row;
    }

    LinearLayout card() {
        LinearLayout card = column();
        card.setBackground(shape(surface, 24));
        card.setClipToOutline(true);
        return card;
    }

    TextView label(String words, float size, int color, int weight) {
        TextView label = new TextView(context);
        label.setText(words);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        return label;
    }

    ImageView icon(int drawable, int color, int size) {
        ImageView icon = new ImageView(context);
        icon.setImageResource(drawable);
        icon.setImageTintList(ColorStateList.valueOf(color));
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return icon;
    }

    /** An icon in the middle of a filled circle. */
    ImageView badge(int drawable, int color, int fill, int size) {
        ImageView badge = icon(drawable, color, size);
        int space = dp(size / 5f);
        badge.setPadding(space, space, space, space);
        badge.setBackground(shape(fill, size));
        return badge;
    }

    GradientDrawable shape(int fill, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    /** Makes a view react to touch, in its own shape. */
    void onTap(View view, Runnable action) {
        Drawable own = view.getBackground();
        int wave = Color.argb(28, Color.red(strong), Color.green(strong), Color.blue(strong));
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(wave), own,
                own == null ? shape(Color.WHITE, 0) : own.getConstantState().newDrawable()));
        view.setOnClickListener(tapped -> action.run());
    }

    static LinearLayout.LayoutParams fullWidth(int above) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = above;
        return params;
    }
}

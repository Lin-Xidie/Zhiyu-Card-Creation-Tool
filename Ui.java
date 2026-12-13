package com.zhiyu.nativeapp;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 极简 UI 工具：统一颜色、圆角、字号、图标 */
public final class Ui {
    public static final int BG = 0xFF141416;
    public static final int SURFACE = 0xFF1C1C20;
    public static final int SURFACE_2 = 0xFF232328;
    public static final int HAIR = 0xFF2A2A30;
    public static final int TEXT = 0xFFECECEF;
    public static final int SUB = 0xFFB0B0B8;
    public static final int MUTED = 0xFF8A8A93;
    public static final int ACCENT = 0xFFFF9358;
    public static final int CODE_BG = 0xFF1E1E1E;

    private Ui() {}

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    public static GradientDrawable round(int color, float radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable roundStroke(int color, float radiusDp, int strokeColor, float strokeDp, Context c) {
        GradientDrawable d = round(color, radiusDp, c);
        d.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor);
        return d;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static TextView text(Context c, String s, float size, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setLetterSpacing(0f);
        return t;
    }

    public static TextView sectionLabel(Context c, String s) {
        TextView t = text(c, s, 12f, MUTED);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(dp(c, 2), dp(c, 14), 0, dp(c, 7));
        return t;
    }

    public static EditText input(Context c, String value, int lines) {
        EditText e = new EditText(c);
        e.setText(value == null ? "" : value);
        e.setTextSize(15f);
        e.setTextColor(TEXT);
        e.setHintTextColor(0xFF5A5A62);
        e.setBackground(roundStroke(0x0AFFFFFF, 14, 0x14FFFFFF, 1, c));
        e.setPadding(dp(c, 13), dp(c, 11), dp(c, 13), dp(c, 11));
        e.setMinLines(lines);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setLineSpacing(dp(c, 4), 1f);
        return e;
    }

    public static TextView primaryButton(Context c, String s) {
        TextView b = text(c, s, 14f, 0xFF1A0B02);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFFA16B, 0xFFF0803F});
        d.setCornerRadius(dp(c, 11));
        b.setBackground(d);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 16), dp(c, 9), dp(c, 16), dp(c, 9));
        b.setClickable(true);
        return b;
    }

    public static TextView ghostButton(Context c, String s) {
        TextView b = text(c, s, 13f, 0xFFA8A8B0);
        b.setBackground(roundStroke(0x10FFFFFF, 11, 0x16FFFFFF, 1, c));
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        b.setClickable(true);
        return b;
    }

    public static TextView pill(Context c, String s) {
        TextView b = text(c, s, 12f, 0xFFB8B8C0);
        b.setBackground(roundStroke(0x0FFFFFFF, 999, 0x14FFFFFF, 1, c));
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 11), dp(c, 6), dp(c, 11), dp(c, 6));
        b.setClickable(true);
        return b;
    }

    public static ImageView icon(Context c, int res, int color) {
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        i.setColorFilter(color);
        i.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return i;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(0xFF1C1C20);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.7f)));
        p.topMargin = dp(c, 6);
        p.bottomMargin = dp(c, 6);
        v.setLayoutParams(p);
        return v;
    }

    public static void setMargins(View v, int l, int t, int r, int b) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) lp).setMargins(l, t, r, b);
        }
    }
}

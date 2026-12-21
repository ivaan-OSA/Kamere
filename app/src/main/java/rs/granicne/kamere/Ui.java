package rs.granicne.kamere;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/** Colours and small helpers shared by the screens. */
final class Ui {

    static final int BG = Color.parseColor("#008B8B");        // dark cyan background
    static final int BAR = Color.parseColor("#006A6A");       // top bar
    static final int CARD = Color.parseColor("#0B3D3D");      // camera / list cards
    static final int CARD_EDGE = Color.parseColor("#4FD1C5");
    static final int ACCENT = Color.parseColor("#FFC94D");    // counts, selected set text
    static final int TEXT = Color.WHITE;
    static final int TEXT_DIM = Color.parseColor("#B8E3E3");
    static final int CHIP = Color.parseColor("#0B4F4F");
    static final int CHIP_SELECTED = Color.WHITE;
    static final int OK = Color.parseColor("#7CE38B");

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable rounded(Context c, int fill, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0) g.setStroke(dp(c, strokeDp), strokeColor);
        return g;
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /**
     * Keeps the screen's content clear of Android's status bar (top) and navigation bar (bottom).
     * Android 15 draws apps under those bars, so without this the top line was covered.
     */
    @SuppressWarnings("deprecation")
    static void keepClearOfSystemBars(android.view.View root) {
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int l, t, r, b;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars()
                                | android.view.WindowInsets.Type.displayCutout());
                l = i.left;
                t = i.top;
                r = i.right;
                b = i.bottom;
            } else {
                l = insets.getSystemWindowInsetLeft();
                t = insets.getSystemWindowInsetTop();
                r = insets.getSystemWindowInsetRight();
                b = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(l, t, r, b);
            return insets;
        });
        root.requestApplyInsets();
    }

    /** A web view that keeps links inside the app. */
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    static android.webkit.WebView webView(Context c) {
        android.webkit.WebView w = new android.webkit.WebView(c);
        w.getSettings().setJavaScriptEnabled(true);
        w.getSettings().setDomStorageEnabled(true);
        w.setWebViewClient(new android.webkit.WebViewClient());
        w.setBackgroundColor(Color.WHITE);
        return w;
    }

    /** A pill-shaped clickable label. */
    static TextView pill(Context c, String s, int fill, int textColor) {
        TextView t = text(c, s, 15, textColor, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        t.setBackground(rounded(c, fill, 22, CARD_EDGE, 1));
        t.setClickable(true);
        return t;
    }
}

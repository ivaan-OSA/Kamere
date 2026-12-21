package rs.granicne.kamere;

import android.app.Activity;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Waiting time at a crossing: the BorderAlarm page for it, inside the app. */
public class WaitActivity extends Activity {

    static final String EXTRA_URL = "url";
    static final String EXTRA_TITLE = "title";

    private WebView web;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.BAR);
        getWindow().setNavigationBarColor(Ui.BAR);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BAR);
        Ui.keepClearOfSystemBars(root);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        root.addView(bar);

        TextView back = Ui.text(this, "\u2190", 24, Ui.TEXT, true);
        back.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        back.setOnClickListener(v -> finish());
        bar.addView(back);

        String title = getIntent().getStringExtra(EXTRA_TITLE);
        TextView t = Ui.text(this, "\u23F1 \u010cekanje" + (title == null ? "" : ": " + title), 18, Ui.TEXT, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView reload = Ui.text(this, "\u21BB", 22, Ui.TEXT, true);
        reload.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 4), 0);
        reload.setOnClickListener(v -> web.reload());
        bar.addView(reload);

        TextView note = Ui.text(this, "Podaci: BorderAlarm.com (prijave putnika i procena)", 12, Ui.TEXT_DIM, false);
        note.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 6));
        root.addView(note);

        web = Ui.webView(this);
        root.addView(web, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        String url = getIntent().getStringExtra(EXTRA_URL);
        if (url != null) web.loadUrl(url);
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }
}

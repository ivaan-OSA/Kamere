package rs.granicne.kamere;

import android.app.Activity;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Waiting time at a crossing: the figure for each direction, with a link to the site it comes from. */
public class WaitActivity extends Activity {

    static final String EXTRA_CAMERA = "camera";

    private WaitView wait;
    private Camera camera;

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

        camera = new CameraRepository(this).findById(getIntent().getStringExtra(EXTRA_CAMERA));
        TextView t = Ui.text(this, "\u23F1 \u010cekanje" + (camera == null ? "" : ": " + camera.crossing), 18, Ui.TEXT, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView reload = Ui.text(this, "\u21BB", 22, Ui.TEXT, true);
        reload.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 4), 0);
        reload.setOnClickListener(v -> wait.reload());
        bar.addView(reload);

        wait = new WaitView(this);
        root.addView(wait, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

    }

    @Override
    protected void onStart() {
        super.onStart();
        if (camera != null) wait.show(camera);
    }

    @Override
    protected void onStop() {
        wait.stop();
        super.onStop();
    }
}

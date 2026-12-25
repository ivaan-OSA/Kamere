package rs.granicne.kamere;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Waiting time at one crossing, drawn the same way whichever site it comes from. */
final class WaitView extends ScrollView {

    private static final long REFRESH_MS = 10 * 60 * 1000;

    private final LinearLayout box;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Camera camera;
    private int generation; // answers that arrive after a newer request are ignored

    WaitView(Context context) {
        super(context);
        setFillViewport(true);
        setBackgroundColor(Ui.CARD);
        box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.dp(context, 12);
        box.setPadding(p, p, p, p);
        addView(box);
    }

    void show(Camera c) {
        camera = c;
        box.removeAllViews();
        message("Tražim čekanje…");
        reload();
    }

    void reload() {
        if (camera == null) return;
        final int gen = ++generation;
        handler.removeCallbacksAndMessages(null);
        WaitLoader.load(camera, result -> {
            if (gen != generation) return;
            render(result);
            handler.postDelayed(this::reload, REFRESH_MS);
        });
    }

    void stop() {
        generation++;
        handler.removeCallbacksAndMessages(null);
    }

    private void render(WaitData.Result result) {
        box.removeAllViews();
        String[] hours = result.hours;
        String known = hours == null ? camera.hours : hours[0] + "–" + hours[1];
        if (hours != null && !WaitData.isOpen(hours, new Date())) {
            message("Prelaz je sada zatvoren.\nRadno vreme: " + known);
            link(WaitData.BALKAN_BORDERS, camera.waitBb);
            return;
        }
        for (WaitData.Row row : result.rows) addRow(row, result.failed);
        if (result.rows.isEmpty()) message("Nema podataka o čekanju.");
        if (!known.isEmpty()) message("Radno vreme: " + known);
    }

    private void addRow(WaitData.Row row, boolean failed) {
        Context c = getContext();
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(c, 12);
        card.setPadding(p, Ui.dp(c, 8), p, Ui.dp(c, 8));
        card.setBackground(Ui.rounded(c, Ui.CHIP, 12, 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(c, 8);
        box.addView(card, lp);

        if (!row.into.isEmpty()) {
            card.addView(Ui.text(c, Countries.flag(row.from) + " " + Countries.name(row.from)
                    + "  →  " + Countries.name(row.into) + " " + Countries.flag(row.into),
                    15, Ui.TEXT_DIM, true));
        }
        WaitData.Figure f = row.figure;
        if (f == null) {
            card.addView(Ui.text(c, failed ? "Podatak trenutno nije dostupan" : "Nema podataka o čekanju",
                    16, Ui.TEXT, false));
            // still a way to look for oneself
            if (!camera.waitBb.isEmpty()) source(card, WaitData.BALKAN_BORDERS, camera.waitBb, "");
            else if (camera.waitBa.get(row.into) != null) {
                source(card, WaitData.BORDER_ALARM, camera.waitBa.get(row.into), "");
            } else if (!camera.wait.isEmpty()) source(card, WaitData.BORDER_ALARM, camera.wait, "");
            return;
        }
        int color = f.isGeneral() || f.minutes < 30 ? Ui.OK : Ui.ACCENT;
        card.addView(Ui.text(c, "\u23F1 " + f.text(), 26, color, true));
        if (f.isGeneral()) {
            card.addView(Ui.text(c, "Nije prijavljeno duže zadržavanje", 13, Ui.TEXT_DIM, false));
        }
        source(card, f.site, f.url, f.time == 0 ? "" : "  ·  " + clock(f.time));
    }

    private void source(LinearLayout card, String site, String url, String after) {
        Context c = getContext();
        LinearLayout line = new LinearLayout(c);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 4));
        line.addView(Ui.text(c, "Izvor: ", 13, Ui.TEXT_DIM, false));
        TextView name = Ui.text(c, site + " ↗", 14, Ui.TEXT, true);
        name.setPaintFlags(name.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        line.addView(name);
        line.addView(Ui.text(c, after, 13, Ui.TEXT_DIM, false));
        line.setOnClickListener(v -> open(url));
        card.addView(line);
    }

    private void link(String site, String url) {
        if (!url.isEmpty()) source(box, site, url, "");
    }

    private void message(String s) {
        TextView t = Ui.text(getContext(), s, 15, Ui.TEXT, false);
        t.setPadding(0, Ui.dp(getContext(), 4), 0, Ui.dp(getContext(), 4));
        box.addView(t);
    }

    /** Today: "14:20", otherwise "24.12. 21:05". */
    private static String clock(long time) {
        SimpleDateFormat day = new SimpleDateFormat("d.M.", Locale.US);
        SimpleDateFormat hour = new SimpleDateFormat("HH:mm", Locale.US);
        day.setTimeZone(WaitData.ZONE);
        hour.setTimeZone(WaitData.ZONE);
        String d = day.format(new Date(time));
        return (d.equals(day.format(new Date())) ? "" : d + " ") + hour.format(new Date(time));
    }

    private void open(String url) {
        try {
            getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(getContext(), url, Toast.LENGTH_LONG).show();
        }
    }
}

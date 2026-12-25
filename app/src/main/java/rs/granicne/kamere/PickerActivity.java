package rs.granicne.kamere;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Camera list, two steps:
 *   1) country pairs ("🇷🇸 SRBIJA – HRVATSKA 🇭🇷 · Prelaza: 2 · Kamera: 4")
 *   2) crossings in that pair, each with its cameras (ulaz / izlaz).
 * Only cameras that answer right now are shown.
 */
public class PickerActivity extends Activity {

    static final String EXTRA_PANEL = "panel";
    static final String EXTRA_CURRENT = "current";
    static final String EXTRA_CAMERA = "camera";

    private static final String ALL = "";

    private List<Camera> all;
    private final Map<String, Boolean> alive = new HashMap<>();
    private int checkedCount;

    private String countryFilter = ALL;
    private String openGroup;      // null = showing the list of country pairs
    private String currentId;

    private TextView headerTitle;
    private TextView statusLine;
    private LinearLayout chips;
    private View chipsScroll;
    private LinearLayout list;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.BAR);
        getWindow().setNavigationBarColor(Ui.BG);
        currentId = getIntent().getStringExtra(EXTRA_CURRENT);
        all = new CameraRepository(this).getAll();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BAR);
        Ui.keepClearOfSystemBars(root);

        // top bar
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(Ui.BAR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        root.addView(bar);

        TextView back = Ui.text(this, "←", 24, Ui.TEXT, true);
        back.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        back.setOnClickListener(v -> onBackPressed());
        bar.addView(back);

        headerTitle = Ui.text(this, "Izaberi kameru", 20, Ui.TEXT, true);
        bar.addView(headerTitle);

        // country filter chips
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setBackgroundColor(Ui.BAR);
        chips = new LinearLayout(this);
        chips.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), Ui.dp(this, 10));
        hs.addView(chips);
        chipsScroll = hs;
        root.addView(hs);

        statusLine = Ui.text(this, "", 13, Ui.TEXT_DIM, false);
        statusLine.setBackgroundColor(Ui.BG);
        statusLine.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), 0);
        root.addView(statusLine);

        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 12);
        list.setPadding(p, p / 2, p, p);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);

        buildChips();
        render();

        // Check which cameras work; the list updates while the answers come in.
        List<Camera> toCheck = new ArrayList<>();
        for (Camera c : all) {
            if (c.custom || c.isWaitOnly()) alive.put(c.id, true); // nothing to check
            else toCheck.add(c);
        }
        checkedCount = 0;
        if (toCheck.isEmpty()) {
            updateStatus(0, 0);
        } else {
            CameraCheck.checkAll(toCheck, (camera, ok, done, total) -> {
                alive.put(camera.id, ok);
                checkedCount = done;
                updateStatus(done, total);
                if (done == total || done % 10 == 0) render();
            });
        }
    }

    private boolean visible(Camera c) {
        Boolean ok = alive.get(c.id);
        return ok == null || ok; // not checked yet → show for now
    }

    private void updateStatus(int done, int total) {
        if (done < total) {
            statusLine.setText("Proveravam koje kamere rade… " + done + "/" + total);
            return;
        }
        int working = 0;
        for (Camera c : all) if (!c.custom && !c.isWaitOnly() && Boolean.TRUE.equals(alive.get(c.id))) working++;
        if (working == 0 && total > 0) {
            // probably no internet: show everything rather than an empty list
            alive.clear();
            statusLine.setText("Ne mogu da proverim kamere (ima li interneta?). Prikazane su sve.");
        } else {
            statusLine.setText("Prikazane su samo kamere koje trenutno rade: " + working + " od " + total + ".");
        }
    }

    // ---------- country chips ----------

    private void buildChips() {
        chips.removeAllViews();
        Set<String> countries = new java.util.LinkedHashSet<>();
        for (Camera c : all) if (!c.custom) countries.add(c.country);
        addChip(ALL, "Sve");
        for (String code : countries) {
            addChip(code, Countries.flag(code) + " " + Countries.shortName(code));
        }
    }

    private void addChip(final String code, String label) {
        boolean sel = code.equals(countryFilter);
        TextView chip = Ui.pill(this, label, sel ? Ui.CHIP_SELECTED : Ui.CHIP, sel ? Ui.BAR : Ui.TEXT);
        chip.setOnClickListener(v -> {
            countryFilter = code;
            openGroup = null;
            buildChips();
            render();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Ui.dp(this, 8);
        chips.addView(chip, lp);
    }

    // ---------- drawing the list ----------

    private void render() {
        list.removeAllViews();
        if (openGroup == null) renderGroups();
        else renderCrossings(openGroup);
    }

    /** Cameras grouped by country pair, keeping the order of the list file. */
    private Map<String, List<Camera>> groups() {
        Map<String, List<Camera>> g = new LinkedHashMap<>();
        for (Camera c : all) {
            if (!visible(c)) continue;
            if (!c.custom && !ALL.equals(countryFilter) && !c.country.equals(countryFilter)) continue;
            List<Camera> l = g.get(c.groupKey());
            if (l == null) {
                l = new ArrayList<>();
                g.put(c.groupKey(), l);
            }
            l.add(c);
        }
        return g;
    }

    private void renderGroups() {
        headerTitle.setText("Izaberi kameru");
        chipsScroll.setVisibility(View.VISIBLE);
        Map<String, List<Camera>> g = groups();
        if (g.isEmpty()) {
            list.addView(Ui.text(this, "Trenutno nema kamera koje rade.", 16, Ui.TEXT, false));
            return;
        }
        for (Map.Entry<String, List<Camera>> e : g.entrySet()) {
            final String key = e.getKey();
            List<Camera> cams = e.getValue();
            Camera first = cams.get(0);
            Set<String> crossings = new HashSet<>();
            int camCount = 0;
            boolean hasCurrent = false;
            for (Camera c : cams) {
                crossings.add(c.crossing);
                if (!c.isWaitOnly()) camCount++;
                if (c.id.equals(currentId)) hasCurrent = true;
            }

            String title = first.custom
                    ? "★ MOJE KAMERE"
                    : Countries.flag(first.country) + " " + Countries.name(first.country).toUpperCase()
                      + " – " + Countries.name(first.neighbor).toUpperCase() + " " + Countries.flag(first.neighbor);

            LinearLayout card = card(hasCurrent);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            card.addView(row);

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            texts.addView(Ui.text(this, title, 18, Ui.TEXT, true));

            LinearLayout counts = new LinearLayout(this);
            counts.setPadding(0, Ui.dp(this, 6), 0, 0);
            TextView a = Ui.text(this, "Prelaza: " + crossings.size(), 15, Ui.TEXT_DIM, true);
            TextView b = Ui.text(this, camCount > 0 ? "Kamera: " + camCount : "\u23F1 samo \u010dekanje",
                    15, Ui.ACCENT, true);
            b.setPadding(Ui.dp(this, 18), 0, 0, 0);
            counts.addView(a);
            counts.addView(b);
            texts.addView(counts);

            TextView arrow = Ui.text(this, "→", 22, Ui.OK, true);
            arrow.setGravity(Gravity.CENTER);
            arrow.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
            arrow.setBackground(Ui.rounded(this, Ui.CHIP, 10, 0, 0));
            row.addView(arrow);

            card.setOnClickListener(v -> {
                openGroup = key;
                render();
                scroll.scrollTo(0, 0);
            });
        }
    }

    private void renderCrossings(String key) {
        chipsScroll.setVisibility(View.GONE);
        List<Camera> cams = groups().get(key);
        if (cams == null || cams.isEmpty()) {
            openGroup = null;
            renderGroups();
            return;
        }
        Camera first = cams.get(0);
        headerTitle.setText(first.custom ? "Moje kamere"
                : Countries.shortName(first.country) + " → " + Countries.shortName(first.neighbor));

        Map<String, List<Camera>> byCrossing = new LinkedHashMap<>();
        for (Camera c : cams) {
            List<Camera> l = byCrossing.get(c.crossing);
            if (l == null) {
                l = new ArrayList<>();
                byCrossing.put(c.crossing, l);
            }
            l.add(c);
        }

        for (Map.Entry<String, List<Camera>> e : byCrossing.entrySet()) {
            LinearLayout card = card(false);
            Camera c0 = e.getValue().get(0);
            String flag = c0.custom ? "★ " : Countries.flag(c0.country) + " ";
            card.addView(Ui.text(this, flag + e.getKey(), 18, Ui.TEXT, true));
            if (!c0.source.isEmpty()) {
                TextView src = Ui.text(this, "Izvor: " + c0.source, 13, Ui.TEXT_DIM, false);
                src.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 4));
                card.addView(src);
            }
            for (final Camera c : e.getValue()) {
                boolean sel = c.id.equals(currentId);
                String label;
                if (c.isWaitOnly()) {
                    label = c.hasWait() ? "\u23F1 nema kamere \u2013 samo \u010dekanje"
                            : "nema kamere ni podataka o \u010dekanju";
                } else {
                    String kind = c.isImage() ? "  \uD83D\uDDBC\uFE0F slika" : "  \uD83C\uDFA5 video";
                    label = (c.direction.isEmpty() ? "kamera" : c.direction) + kind;
                }
                TextView btn = Ui.pill(this, (sel ? "✔ " : "") + label,
                        sel ? Ui.CHIP_SELECTED : Ui.BG, sel ? Ui.BAR : Ui.TEXT);
                btn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                btn.setOnClickListener(v -> choose(c));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.topMargin = Ui.dp(this, 8);
                card.addView(btn, lp);
            }
        }
    }

    private LinearLayout card(boolean highlighted) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 14);
        card.setPadding(p, p, p, p);
        card.setBackground(Ui.rounded(this, Ui.CARD, 16,
                highlighted ? Ui.ACCENT : Ui.CARD_EDGE, highlighted ? 2 : 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 10);
        list.addView(card, lp);
        return card;
    }

    private void choose(Camera c) {
        Intent data = new Intent();
        data.putExtra(EXTRA_PANEL, getIntent().getIntExtra(EXTRA_PANEL, 0));
        data.putExtra(EXTRA_CAMERA, c.id);
        setResult(RESULT_OK, data);
        finish();
    }

    @Override
    public void onBackPressed() {
        if (openGroup != null) {
            openGroup = null;
            render();
        } else {
            super.onBackPressed();
        }
    }
}

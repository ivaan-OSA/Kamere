package rs.granicne.kamere;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Main screen: Set 1 – Set 2 – Set 3 on top, two cameras below.
 * Every set remembers its own two cameras.
 */
public class MainActivity extends Activity implements CameraPanel.Listener {

    static final int REQ_PICK = 7;
    private static final int SETS = 3;

    /** Starting cameras for each set (set → [top, bottom]). */
    private static final String[][] DEFAULTS = {
            {"rs-presevo-izlaz", "mk-tabanovce"},        // Srbija → Makedonija
            {"mk-bogorodica", "mk-dojran"},              // Makedonija → Grčka
            {"rs-sremskaraca-izlaz", "ba-ra02-ulaz"},    // Srbija → BiH
    };

    private CameraRepository repo;
    private SharedPreferences prefs;
    private int currentSet;

    private LinearLayout panelsBox;
    private View gap;
    private final CameraPanel[] panels = new CameraPanel[2];
    private final TextView[] setTabs = new TextView[SETS];
    private View topArea;
    private CameraPanel fullScreenPanel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Ui.BAR);
        getWindow().setNavigationBarColor(Ui.BG);

        repo = new CameraRepository(this);
        prefs = getSharedPreferences("panels", MODE_PRIVATE);
        currentSet = prefs.getInt("current_set", 0);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BAR);
        Ui.keepClearOfSystemBars(root); // the top line no longer sits under the notification bar

        // --- top: title bar + set tabs ---
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setBackgroundColor(Ui.BAR);
        topArea = top;
        root.addView(top);

        LinearLayout titleBar = new LinearLayout(this);
        titleBar.setGravity(Gravity.CENTER_VERTICAL);
        titleBar.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 4));
        top.addView(titleBar);

        TextView appTitle = Ui.text(this, "📷  Granične kamere", 20, Ui.TEXT, true);
        titleBar.addView(appTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final TextView more = Ui.text(this, "⋮", 26, Ui.TEXT, true);
        more.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        more.setOnClickListener(v -> showMenu(more));
        titleBar.addView(more);

        LinearLayout tabs = new LinearLayout(this);
        int pad = Ui.dp(this, 10);
        tabs.setPadding(pad, Ui.dp(this, 4), pad, pad);
        top.addView(tabs);
        for (int i = 0; i < SETS; i++) {
            final int index = i;
            TextView tab = Ui.pill(this, "", Ui.CHIP, Ui.TEXT);
            tab.setOnClickListener(v -> switchSet(index));
            tab.setOnLongClickListener(v -> {
                renameSet(index);
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = Ui.dp(this, 8);
            tabs.addView(tab, lp);
            setTabs[i] = tab;
        }

        // --- the two cameras ---
        panelsBox = new LinearLayout(this);
        panelsBox.setBackgroundColor(Ui.BG);
        panelsBox.setPadding(pad, pad, pad, pad);
        root.addView(panelsBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        panels[0] = new CameraPanel(this, this);
        panels[1] = new CameraPanel(this, this);
        gap = new View(this);
        panelsBox.addView(panels[0]);
        panelsBox.addView(gap);
        panelsBox.addView(panels[1]);
        applyOrientation(getResources().getConfiguration().orientation);

        setContentView(root);

        refreshTabs();
        loadSetCameras();

        repo.refresh(success -> {
            if (success) loadSetCameras();
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        for (CameraPanel p : panels) p.start();
    }

    @Override
    protected void onStop() {
        for (CameraPanel p : panels) p.stop();
        super.onStop();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyOrientation(newConfig.orientation);
    }

    /** Portrait: one camera above the other. Landscape: side by side. */
    private void applyOrientation(int orientation) {
        boolean landscape = orientation == Configuration.ORIENTATION_LANDSCAPE;
        panelsBox.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        int g = Ui.dp(this, 10);
        for (CameraPanel p : panels) {
            p.setLayoutParams(landscape
                    ? new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                    : new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        gap.setLayoutParams(landscape
                ? new LinearLayout.LayoutParams(g, LinearLayout.LayoutParams.MATCH_PARENT)
                : new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, g));
    }

    // ---------- sets ----------

    private String setName(int i) {
        return prefs.getString("set" + i + "_name", "Set " + (i + 1));
    }

    private void refreshTabs() {
        for (int i = 0; i < SETS; i++) {
            TextView t = setTabs[i];
            t.setText(setName(i));
            boolean sel = i == currentSet;
            t.setBackground(Ui.rounded(this, sel ? Ui.CHIP_SELECTED : Ui.CHIP, 22, Ui.CARD_EDGE, 1));
            t.setTextColor(sel ? Ui.BAR : Ui.TEXT);
        }
    }

    private void switchSet(int index) {
        if (index == currentSet) return;
        if (fullScreenPanel != null) onFullScreenRequested(fullScreenPanel);
        currentSet = index;
        prefs.edit().putInt("current_set", index).apply();
        refreshTabs();
        loadSetCameras();
    }

    private String key(int set, int panel) {
        return "set" + set + "_panel" + panel;
    }

    /** Puts the current set's cameras into the two cards (only changes what is different). */
    private void loadSetCameras() {
        for (int i = 0; i < 2; i++) {
            String id = prefs.getString(key(currentSet, i), DEFAULTS[currentSet][i]);
            Camera fresh = repo.findById(id);
            Camera current = panels[i].getCamera();
            boolean same = fresh == null ? current == null
                    : current != null && fresh.id.equals(current.id) && fresh.url.equals(current.url)
                      && fresh.referer.equals(current.referer) && fresh.type.equals(current.type)
                      && fresh.waitBb.equals(current.waitBb) && fresh.waitBa.equals(current.waitBa);
            if (!same) panels[i].setCamera(fresh);
        }
    }

    private void renameSet(final int index) {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(setName(index));
        input.setSelectAllOnFocus(true);
        int p = Ui.dp(this, 20);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(p, p / 2, p, 0);
        box.addView(input, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
                .setTitle("Naziv seta")
                .setView(box)
                .setPositiveButton("Sačuvaj", (d, w) -> {
                    String n = input.getText().toString().trim();
                    if (n.length() > 14) n = n.substring(0, 14);
                    prefs.edit().putString("set" + index + "_name",
                            n.isEmpty() ? "Set " + (index + 1) : n).apply();
                    refreshTabs();
                })
                .setNegativeButton("Otkaži", null)
                .show();
    }

    // ---------- picking and full screen ----------

    @Override
    public void onPickRequested(CameraPanel panel) {
        Intent i = new Intent(this, PickerActivity.class);
        i.putExtra(PickerActivity.EXTRA_PANEL, panel == panels[0] ? 0 : 1);
        Camera c = panel.getCamera();
        if (c != null) i.putExtra(PickerActivity.EXTRA_CURRENT, c.id);
        startActivityForResult(i, REQ_PICK);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK || resultCode != RESULT_OK || data == null) return;
        int panel = data.getIntExtra(PickerActivity.EXTRA_PANEL, 0);
        String id = data.getStringExtra(PickerActivity.EXTRA_CAMERA);
        Camera c = repo.findById(id);
        if (c == null) return;
        prefs.edit().putString(key(currentSet, panel), c.id).apply();
        panels[panel].setCamera(c);
    }

    /** Waiting time for the camera's crossing. */
    @Override
    public void onWaitRequested(CameraPanel panel) {
        Camera c = panel.getCamera();
        if (c == null || !c.hasWait()) return;
        Intent i = new Intent(this, WaitActivity.class);
        i.putExtra(WaitActivity.EXTRA_CAMERA, c.id);
        startActivity(i);
    }

    /** Tap on the picture: choose waiting time or another camera. */
    @Override
    public void onPictureTapped(final CameraPanel panel) {
        Camera c = panel.getCamera();
        if (c == null || !c.hasWait()) {
            onPickRequested(panel);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(c.crossing)
                .setItems(new String[]{"\u23F1  \u010cekanje na granici", "\uD83D\uDCF7  Promeni kameru"},
                        (d, which) -> {
                            if (which == 0) onWaitRequested(panel);
                            else onPickRequested(panel);
                        })
                .setNegativeButton("Otka\u017ei", null)
                .show();
    }

    /** Full screen for one camera (the round button on the picture); again to get both back. */
    @Override
    public void onFullScreenRequested(CameraPanel panel) {
        if (fullScreenPanel == null) {
            fullScreenPanel = panel;
            for (CameraPanel p : panels) p.setVisibility(p == panel ? View.VISIBLE : View.GONE);
            gap.setVisibility(View.GONE);
            topArea.setVisibility(View.GONE);
            panel.setFullScreen(true);
        } else {
            fullScreenPanel.setFullScreen(false);
            fullScreenPanel = null;
            for (CameraPanel p : panels) p.setVisibility(View.VISIBLE);
            gap.setVisibility(View.VISIBLE);
            topArea.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onBackPressed() {
        if (fullScreenPanel != null) {
            onFullScreenRequested(fullScreenPanel);
        } else {
            super.onBackPressed();
        }
    }

    // ---------- menu ----------

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 1, "Osveži spisak kamera");
        menu.getMenu().add(0, 2, 2, "Dodaj svoju kameru");
        menu.getMenu().add(0, 3, 3, "Moje kamere (brisanje)");
        menu.getMenu().add(0, 4, 4, "Preimenuj trenutni set");
        menu.getMenu().add(0, 5, 5, "O aplikaciji");
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    Toast.makeText(this, "Preuzimam spisak…", Toast.LENGTH_SHORT).show();
                    repo.refresh(success -> {
                        if (success) loadSetCameras();
                        Toast.makeText(this, success
                                        ? "Spisak je osvežen (" + repo.getAll().size() + " kamera)"
                                        : "Nema interneta ili spisak nije dostupan",
                                Toast.LENGTH_LONG).show();
                    });
                    return true;
                case 2:
                    showAddDialog();
                    return true;
                case 3:
                    showMineDialog();
                    return true;
                case 4:
                    renameSet(currentSet);
                    return true;
                case 5:
                    showAbout();
                    return true;
                default:
                    return false;
            }
        });
        menu.show();
    }

    private void showAddDialog() {
        int pad = Ui.dp(this, 20);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(pad, pad / 2, pad, 0);

        final EditText name = new EditText(this);
        name.setHint("Naziv (npr. Kelebija ulaz)");
        name.setSingleLine(true);
        form.addView(name);

        final EditText url = new EditText(this);
        url.setHint("Adresa kamere (https://…)");
        url.setSingleLine(true);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        form.addView(url);

        TextView help = new TextView(this);
        help.setText("Adresa može biti video prenos (.m3u8) ili slika (.jpg). "
                + "Svoje kamere naći ćeš na vrhu spiska, pod „Moje kamere“.");
        help.setPadding(0, pad / 2, 0, 0);
        form.addView(help);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Dodaj svoju kameru")
                .setView(form)
                .setPositiveButton("Sačuvaj", null)
                .setNegativeButton("Otkaži", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String n = name.getText().toString().trim();
                    String u = url.getText().toString().trim();
                    if (n.isEmpty()) {
                        name.setError("Upiši naziv");
                        return;
                    }
                    if (!u.startsWith("http://") && !u.startsWith("https://")) {
                        url.setError("Adresa mora da počne sa http:// ili https://");
                        return;
                    }
                    Camera c = new Camera("custom-" + System.currentTimeMillis(), "", "", n, "",
                            Camera.guessType(u), u, "", "moja kamera", 30, 0, "",
                            "", java.util.Collections.emptyMap(), "", true);
                    repo.addCustom(c);
                    dialog.dismiss();
                    askWhereToShow(c);
                }));
        dialog.show();
    }

    private void askWhereToShow(final Camera c) {
        boolean landscape = panelsBox.getOrientation() == LinearLayout.HORIZONTAL;
        new AlertDialog.Builder(this)
                .setTitle("Kamera je dodata")
                .setMessage("Gde želiš da je prikažeš u ovom setu?")
                .setPositiveButton(landscape ? "Levo" : "Gore", (d, w) -> showIn(0, c))
                .setNeutralButton(landscape ? "Desno" : "Dole", (d, w) -> showIn(1, c))
                .setNegativeButton("Kasnije", null)
                .show();
    }

    private void showIn(int index, Camera c) {
        panels[index].setCamera(c);
        prefs.edit().putString(key(currentSet, index), c.id).apply();
    }

    private void showMineDialog() {
        final List<Camera> mine = repo.getCustom();
        if (mine.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Moje kamere")
                    .setMessage("Još nisi dodao nijednu svoju kameru.")
                    .setPositiveButton("U redu", null)
                    .show();
            return;
        }
        String[] titles = new String[mine.size()];
        for (int i = 0; i < mine.size(); i++) titles[i] = mine.get(i).crossing;
        new AlertDialog.Builder(this)
                .setTitle("Dodirni kameru da je obrišeš")
                .setItems(titles, (d, which) -> confirmDelete(mine.get(which)))
                .setNegativeButton("Zatvori", null)
                .show();
    }

    private void confirmDelete(final Camera c) {
        new AlertDialog.Builder(this)
                .setTitle("Obrisati kameru?")
                .setMessage(c.crossing)
                .setPositiveButton("Obriši", (d, w) -> {
                    repo.removeCustom(c.id);
                    for (int i = 0; i < 2; i++) {
                        Camera cur = panels[i].getCamera();
                        if (cur != null && cur.id.equals(c.id)) panels[i].setCamera(null);
                    }
                    Toast.makeText(this, "Obrisano", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Ne", null)
                .show();
    }

    private void showAbout() {
        String version;
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            version = "?";
        }
        new AlertDialog.Builder(this)
                .setTitle("Granične kamere " + version)
                .setMessage("Kamere sa graničnih prelaza na putu ka EU.\n\n"
                        + "Izvori: MUP Srbije, AMSS, AMSRS, BIHAMK, JP Državni putevi "
                        + "S. Makedonije, Agencija za puteve Bugarske, Carina Moldavije.\n\n"
                        + "Kako se koristi:\n"
                        + "• Set 1 / 2 / 3: svaki set pamti svoje dve kamere.\n"
                        + "• Drži prst na setu da mu promeniš naziv.\n"
                        + "\u2022 Dodirni sliku: \u010dekanje na granici ili druga kamera.\n"
                        + "\u2022 Okruglo dugme \u26F6 na slici: ceo ekran.\n"
                        + "\u2022 \u010cekanje: Balkan Borders (podaci grani\u010dnih "
                        + "slu\u017ebi) i BorderAlarm (prijave putnika). Dodirni naziv sajta da ga otvori\u0161.\n"
                        + "• Makedonske kamere kasne oko 1–2 minuta, a slike iz BiH "
                        + "se osvežavaju jednom u minutu.")
                .setPositiveButton("U redu", null)
                .show();
    }
}

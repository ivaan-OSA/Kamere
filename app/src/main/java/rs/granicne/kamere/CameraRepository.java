package rs.granicne.kamere;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Keeps the camera list.
 * 1) The shared list lives on the internet (GitHub) and is downloaded on every start,
 *    so new cameras appear without reinstalling the app.
 * 2) Cameras the user adds by hand are stored only on the phone.
 */
public final class CameraRepository {

    public interface RefreshCallback {
        void onDone(boolean success);
    }

    private static final String PREFS = "kamere";
    private static final String KEY_REMOTE = "remote_json";
    private static final String KEY_CUSTOM = "custom_json";

    private final Context context;
    private final SharedPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    public CameraRepository(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** All cameras: shared list first, then the user's own. */
    public List<Camera> getAll() {
        List<Camera> list = new ArrayList<>(getShared());
        list.addAll(getCustom());
        return list;
    }

    public Camera findById(String id) {
        if (id == null) return null;
        for (Camera c : getAll()) {
            if (c.id.equals(id)) return c;
        }
        return null;
    }

    private List<Camera> getShared() {
        String cached = prefs.getString(KEY_REMOTE, null);
        if (cached != null) {
            List<Camera> parsed = parseList(cached);
            if (!parsed.isEmpty()) return parsed;
        }
        return parseList(readAsset("cameras.json"));
    }

    public List<Camera> getCustom() {
        List<Camera> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                list.add(Camera.fromJson(arr.getJSONObject(i), true));
            }
        } catch (JSONException ignored) {
        }
        return list;
    }

    public void addCustom(Camera camera) {
        List<Camera> list = getCustom();
        list.add(camera);
        saveCustom(list);
    }

    public void removeCustom(String id) {
        List<Camera> list = getCustom();
        List<Camera> keep = new ArrayList<>();
        for (Camera c : list) {
            if (!c.id.equals(id)) keep.add(c);
        }
        saveCustom(keep);
    }

    private void saveCustom(List<Camera> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Camera c : list) arr.put(c.toJson());
        } catch (JSONException ignored) {
        }
        prefs.edit().putString(KEY_CUSTOM, arr.toString()).apply();
    }

    /** Downloads the shared list in the background. */
    public void refresh(final RefreshCallback callback) {
        executor.execute(() -> {
            boolean ok = false;
            try {
                String text = download(BuildConfig.CAMERAS_URL);
                if (!parseList(text).isEmpty()) {
                    prefs.edit().putString(KEY_REMOTE, text).apply();
                    ok = true;
                }
            } catch (Exception ignored) {
            }
            final boolean result = ok;
            main.post(() -> callback.onDone(result));
        });
    }

    private static List<Camera> parseList(String text) {
        List<Camera> list = new ArrayList<>();
        if (text == null) return list;
        try {
            JSONArray arr = new JSONObject(text).getJSONArray("cameras");
            for (int i = 0; i < arr.length(); i++) {
                try {
                    list.add(Camera.fromJson(arr.getJSONObject(i), false));
                } catch (JSONException ignored) {
                    // skip one broken entry, keep the rest
                }
            }
        } catch (JSONException ignored) {
        }
        return list;
    }

    private String readAsset(String name) {
        try (InputStream in = context.getAssets().open(name)) {
            return readAll(in);
        } catch (IOException e) {
            return null;
        }
    }

    static String download(String address) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setUseCaches(false);
        conn.setRequestProperty("Cache-Control", "no-cache");
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) GranicneKamere/1.0");
        try {
            if (conn.getResponseCode() != 200) {
                throw new IOException("HTTP " + conn.getResponseCode());
            }
            try (InputStream in = conn.getInputStream()) {
                return readAll(in);
            }
        } finally {
            conn.disconnect();
        }
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}

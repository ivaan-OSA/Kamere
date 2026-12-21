package rs.granicne.kamere;

import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Checks which cameras are sending a picture right now, so the list shows only working ones.
 * Results are remembered for a few minutes.
 */
final class CameraCheck {

    interface Listener {
        void onChecked(Camera camera, boolean ok, int done, int total);
    }

    private static final long VALID_MS = 5 * 60 * 1000;
    private static final Map<String, long[]> CACHE = new HashMap<>(); // id -> {ok(1/0), time}
    private static final ExecutorService POOL = Executors.newFixedThreadPool(8);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private CameraCheck() {
    }

    /** null = not checked yet (or the result is old). */
    static synchronized Boolean cached(String id) {
        long[] r = CACHE.get(id);
        if (r == null || System.currentTimeMillis() - r[1] > VALID_MS) return null;
        return r[0] == 1;
    }

    private static synchronized void remember(String id, boolean ok) {
        CACHE.put(id, new long[]{ok ? 1 : 0, System.currentTimeMillis()});
    }

    static void checkAll(final List<Camera> cameras, final Listener listener) {
        final int total = cameras.size();
        final int[] done = {0};
        for (final Camera c : cameras) {
            Boolean known = cached(c.id);
            if (known != null) {
                done[0]++;
                listener.onChecked(c, known, done[0], total);
                continue;
            }
            POOL.execute(() -> {
                final boolean ok = check(c);
                remember(c.id, ok);
                MAIN.post(() -> {
                    done[0]++;
                    listener.onChecked(c, ok, done[0], total);
                });
            });
        }
    }

    /** Downloads a little of the camera and decides whether it is alive. */
    static boolean check(Camera c) {
        if (c.isWaitOnly()) return true; // nothing to check, it is only a link
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(c.url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(10000);
            conn.setUseCaches(false);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) GranicneKamere/1.0");
            if (!c.referer.isEmpty()) conn.setRequestProperty("Referer", c.referer);
            int code = conn.getResponseCode();
            if (code != 200) return false;
            if (Camera.TYPE_VIDEO.equals(c.type)) return true;

            int limit = c.isImage() ? 8 * 1024 * 1024 : 64 * 1024;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1 && out.size() < limit) out.write(buf, 0, n);
            }
            if (c.isImage()) {
                int size = out.size();
                if (size < 2000) return false;                 // too small to be a picture
                return c.deadSize <= 0 || size != c.deadSize;  // "no signal" placeholder
            }
            String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
            return text.contains("#EXTM3U");
        } catch (Exception e) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}

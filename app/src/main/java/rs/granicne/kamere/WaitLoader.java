package rs.granicne.kamere;

import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Downloads the waiting time for the one crossing the user is looking at.
 * Pages are kept for a few minutes, so the two sites are not asked again on every tap.
 */
final class WaitLoader {

    interface Callback {
        void onLoaded(WaitData.Result result);
    }

    private static final long KEEP_MS = 5 * 60 * 1000;
    private static final long MAX_AGE_MS = 3 * 60 * 60 * 1000; // older reports say nothing about now

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, String> PAGES = new HashMap<>();
    private static final Map<String, Long> PAGE_TIMES = new HashMap<>();

    private WaitLoader() {
    }

    static void load(final Camera camera, final Callback callback) {
        EXECUTOR.execute(() -> {
            final WaitData.Result result = read(camera);
            MAIN.post(() -> callback.onLoaded(result));
        });
    }

    private static WaitData.Result read(Camera c) {
        WaitData.Result result = new WaitData.Result();
        String bbPage = null;
        if (!c.waitBb.isEmpty()) {
            bbPage = page(c.waitBb, result);
            if (bbPage != null) result.hours = WaitData.openingHours(bbPage);
        }
        if (c.neighbor.isEmpty() || (c.waitBb.isEmpty() && c.waitBa.isEmpty())) {
            // entry in the old format: one BorderAlarm page, direction unknown
            if (!c.wait.isEmpty()) {
                result.rows.add(new WaitData.Row("", "", borderAlarm(c.wait, result)));
            }
            return result;
        }
        String[][] ways = {{c.country, c.neighbor}, {c.neighbor, c.country}};
        for (String[] w : ways) {
            WaitData.Figure bb = bbPage == null ? null
                    : WaitData.balkanBorders(bbPage, w[1], c.waitBb);
            WaitData.Figure ba = null;
            String baUrl = c.waitBa.get(w[1]);
            if (baUrl != null && (bb == null || bb.isGeneral())) ba = borderAlarm(baUrl, result);
            result.rows.add(new WaitData.Row(w[0], w[1], WaitData.choose(bb, ba)));
        }
        return result;
    }

    private static WaitData.Figure borderAlarm(String url, WaitData.Result result) {
        String html = page(url, result);
        WaitData.Figure f = html == null ? null : WaitData.borderAlarm(html, url);
        return f != null && System.currentTimeMillis() - f.time <= MAX_AGE_MS ? f : null;
    }

    private static String page(String url, WaitData.Result result) {
        synchronized (PAGES) {
            Long t = PAGE_TIMES.get(url);
            if (t != null && System.currentTimeMillis() - t < KEEP_MS) return PAGES.get(url);
        }
        try {
            String html = CameraRepository.download(url);
            synchronized (PAGES) {
                PAGES.put(url, html);
                PAGE_TIMES.put(url, System.currentTimeMillis());
            }
            return html;
        } catch (IOException | RuntimeException e) {
            result.failed = true;
            return null;
        }
    }
}

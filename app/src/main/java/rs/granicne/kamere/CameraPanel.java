package rs.granicne.kamere;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

/** One camera card: flag + name, the live picture, and the source underneath. */
@OptIn(markerClass = UnstableApi.class)
public final class CameraPanel extends LinearLayout {

    public interface Listener {
        void onPickRequested(CameraPanel panel);
        void onWaitRequested(CameraPanel panel);
        void onPictureTapped(CameraPanel panel);
        void onFullScreenRequested(CameraPanel panel);
    }

    private static final long RETRY_MS = 8000;
    private static final String UA = "Mozilla/5.0 (Linux; Android) GranicneKamere/1.0";

    private final TextView flag;
    private final TextView title;
    private final TextView footer;
    private final TextView fullBtn;
    private final TextView waitBtn;
    private final FrameLayout content;
    private WaitView waitView; // shown for crossings without a camera
    private View tapLayer;
    private final PlayerView playerView;
    private final ImageView imageView;
    private final TextView status;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private Camera camera;
    private ExoPlayer player;
    private boolean started;
    private int generation; // changes on every camera switch; stale callbacks are ignored

    public CameraPanel(Context context, final Listener listener) {
        super(context);
        setOrientation(VERTICAL);
        int p = Ui.dp(context, 10);
        setPadding(p, p, p, Ui.dp(context, 6));
        setBackground(Ui.rounded(context, Ui.CARD, 16, Ui.CARD_EDGE, 1));

        // --- header: flag, name, "Promeni" ---
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOnClickListener(v -> listener.onPickRequested(this));
        addView(header, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        flag = Ui.text(context, "", 22, Ui.TEXT, false);
        header.addView(flag);

        title = Ui.text(context, "Izaberi kameru", 17, Ui.TEXT, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(Ui.dp(context, 8), 0, Ui.dp(context, 8), 0);
        header.addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        waitBtn = Ui.pill(context, "\u23F1 \u010cekanje", Ui.ACCENT, Ui.CARD);
        waitBtn.setTextSize(13);
        waitBtn.setOnClickListener(v -> listener.onWaitRequested(this));
        waitBtn.setVisibility(View.GONE);
        LayoutParams wlp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        wlp.rightMargin = Ui.dp(context, 6);
        header.addView(waitBtn, wlp);

        TextView change = Ui.pill(context, "Promeni", Ui.BG, Ui.TEXT);
        change.setTextSize(13);
        change.setOnClickListener(v -> listener.onPickRequested(this));
        header.addView(change);

        // --- picture ---
        content = new FrameLayout(context);
        content.setBackgroundColor(Color.BLACK);
        LayoutParams clp = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
        clp.topMargin = Ui.dp(context, 8);
        addView(content, clp);

        playerView = new PlayerView(context);
        playerView.setUseController(false);
        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        playerView.setShutterBackgroundColor(Color.BLACK);
        playerView.setKeepContentOnPlayerReset(true);
        content.addView(playerView, matchParent());

        imageView = new ImageView(context);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setVisibility(View.GONE);
        content.addView(imageView, matchParent());

        status = Ui.text(context, "", 15, Color.WHITE, true);
        status.setGravity(Gravity.CENTER);
        status.setShadowLayer(4f, 0f, 0f, Color.BLACK);
        status.setPadding(p * 2, p * 2, p * 2, p * 2);
        content.addView(status, matchParent());

        // Transparent layer: tap the picture to choose "waiting time" or "change camera".
        tapLayer = new View(context);
        tapLayer.setOnClickListener(v -> listener.onPictureTapped(this));
        content.addView(tapLayer, matchParent());

        // Round buttons on the right: reload and full screen.
        LinearLayout buttons = new LinearLayout(context);
        buttons.setOrientation(VERTICAL);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL);
        blp.rightMargin = Ui.dp(context, 8);
        content.addView(buttons, blp);

        TextView reload = roundButton(context, "↻");
        reload.setOnClickListener(v -> reload());
        buttons.addView(reload);
        fullBtn = roundButton(context, "⛶");
        fullBtn.setOnClickListener(v -> listener.onFullScreenRequested(this));
        LayoutParams flp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        flp.topMargin = Ui.dp(context, 10);
        buttons.addView(fullBtn, flp);

        // --- footer: source ---
        footer = Ui.text(context, "", 13, Ui.TEXT_DIM, false);
        footer.setSingleLine(true);
        footer.setEllipsize(TextUtils.TruncateAt.END);
        footer.setPadding(0, Ui.dp(context, 6), 0, 0);
        addView(footer);
    }

    private static FrameLayout.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
    }

    private static TextView roundButton(Context c, String symbol) {
        TextView b = Ui.text(c, symbol, 20, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        int s = Ui.dp(c, 44);
        b.setWidth(s);
        b.setHeight(s);
        b.setBackground(Ui.rounded(c, Color.argb(150, 0, 0, 0), 12, 0, 0));
        b.setClickable(true);
        return b;
    }

    public Camera getCamera() {
        return camera;
    }

    public void setCamera(Camera c) {
        camera = c;
        waitBtn.setVisibility(c != null && c.hasWait() && !c.isWaitOnly() ? View.VISIBLE : View.GONE);
        if (c == null) {
            flag.setText("");
            title.setText("Izaberi kameru");
            footer.setText("");
        } else {
            flag.setText(c.custom ? "★" : Countries.flag(c.country));
            title.setText(c.custom ? c.crossing : c.headline());
            String dir = c.direction.isEmpty() ? "" : c.direction + "  ·  ";
            footer.setText(dir + (c.source.isEmpty() ? "" : "Izvor: " + c.source));
        }
        if (started) {
            stopPlayback();
            startPlayback();
        }
    }

    /** In full screen the card shows a "back to two" symbol instead. */
    public void setFullScreen(boolean full) {
        fullBtn.setText(full ? "❐" : "⛶");
    }

    public void start() {
        if (started) return;
        started = true;
        startPlayback();
    }

    public void stop() {
        if (!started) return;
        started = false;
        stopPlayback();
    }

    private void reload() {
        if (!started) return;
        if (waitView != null) {
            waitView.reload();
            return;
        }
        stopPlayback();
        startPlayback();
    }

    private void startPlayback() {
        generation++;
        if (camera == null) {
            playerView.setVisibility(View.GONE);
            imageView.setVisibility(View.GONE);
            showStatus("Dodirni „Promeni“ da izabereš kameru");
            return;
        }
        // The waiting time must get the finger itself (scrolling, link to the site).
        tapLayer.setVisibility(camera.isWaitOnly() ? View.GONE : View.VISIBLE);
        if (camera.isWaitOnly()) {
            playerView.setVisibility(View.GONE);
            imageView.setVisibility(View.GONE);
            showStatus(null);
            showWait();
            return;
        }
        if (camera.isImage()) {
            playerView.setVisibility(View.GONE);
            imageView.setVisibility(View.VISIBLE);
            showStatus("Učitavanje…");
            loadImage(generation);
        } else {
            imageView.setVisibility(View.GONE);
            playerView.setVisibility(View.VISIBLE);
            startVideo();
        }
    }

    private void stopPlayback() {
        generation++;
        handler.removeCallbacksAndMessages(null);
        if (player != null) {
            playerView.setPlayer(null);
            player.release();
            player = null;
        }
        imageView.setImageDrawable(null);
        if (waitView != null) {
            content.removeView(waitView);
            waitView.stop();
            waitView = null;
        }
    }

    /** No camera at this crossing: the card shows the waiting time instead. */
    private void showWait() {
        waitView = new WaitView(getContext());
        waitView.setPadding(0, 0, Ui.dp(getContext(), 56), 0); // room for the round buttons
        content.addView(waitView, 0, matchParent()); // under the round buttons
        waitView.show(camera);
    }

    // ---------- live video (HLS / MP4) ----------

    private void startVideo() {
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(UA)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(10000)
                .setReadTimeoutMs(15000);
        if (!camera.referer.isEmpty()) {
            Map<String, String> headers = new HashMap<>();
            headers.put("Referer", camera.referer);
            http.setDefaultRequestProperties(headers);
        }

        player = new ExoPlayer.Builder(getContext())
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                .build();
        player.setVolume(0f);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_BUFFERING) {
                    showStatus("Učitavanje…");
                } else if (state == Player.STATE_READY) {
                    showStatus(null);
                } else if (state == Player.STATE_ENDED) {
                    scheduleVideoRetry();
                }
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                showStatus("Kamera trenutno ne radi.\nPokušavam ponovo…");
                scheduleVideoRetry();
            }
        });

        MediaItem.Builder item = new MediaItem.Builder().setUri(camera.url);
        if (Camera.TYPE_HLS.equals(camera.type)) {
            item.setMimeType(MimeTypes.APPLICATION_M3U8);
        }
        player.setMediaItem(item.build());
        playerView.setPlayer(player);
        player.setPlayWhenReady(true);
        player.prepare();
        showStatus("Učitavanje…");
    }

    private void scheduleVideoRetry() {
        final int gen = generation;
        handler.postDelayed(() -> {
            if (gen != generation || player == null) return;
            player.seekToDefaultPosition(); // jump back to "live"
            player.prepare();
        }, RETRY_MS);
    }

    // ---------- still image that refreshes ----------

    private void loadImage(final int gen) {
        final Camera cam = camera;
        new Thread(() -> {
            Bitmap bmp = null;
            boolean dead = false;
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(cam.url).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(15000);
                conn.setUseCaches(false);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", UA);
                if (!cam.referer.isEmpty()) conn.setRequestProperty("Referer", cam.referer);
                byte[] data;
                try (InputStream in = conn.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    data = out.toByteArray();
                } finally {
                    conn.disconnect();
                }
                if (cam.deadSize > 0 && data.length == cam.deadSize) {
                    dead = true;
                } else {
                    bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
                }
            } catch (Exception ignored) {
            }
            final Bitmap result = bmp;
            final boolean noSignal = dead;
            handler.post(() -> {
                if (gen != generation) return;
                if (result != null) {
                    imageView.setImageBitmap(result);
                    showStatus(null);
                } else if (noSignal) {
                    showStatus("Kamera trenutno ne šalje sliku.");
                } else {
                    showStatus("Slika trenutno nije dostupna.\nPokušavam ponovo…");
                }
                long next = result != null ? cam.refreshSeconds * 1000L : 15000L;
                handler.postDelayed(() -> {
                    if (gen == generation) loadImage(gen);
                }, next);
            });
        }).start();
    }

    private void showStatus(String text) {
        if (text == null) {
            status.setVisibility(View.GONE);
        } else {
            status.setText(text);
            status.setVisibility(View.VISIBLE);
        }
    }
}

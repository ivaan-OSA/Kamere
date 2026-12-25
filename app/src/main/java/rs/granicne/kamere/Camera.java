package rs.granicne.kamere;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** One camera: a live video stream (HLS) or a still image that refreshes. */
public final class Camera {

    public static final String TYPE_HLS = "hls";
    public static final String TYPE_VIDEO = "video";
    public static final String TYPE_IMAGE = "image";
    public static final String TYPE_WAIT = "wait"; // crossing without a camera: waiting time only

    public final String id;
    public final String country;   // "RS" – the side the camera is on ("" for own cameras)
    public final String neighbor;  // "HU" – the country on the other side
    public final String crossing;  // "Horgoš"
    public final String direction; // "ulaz u Srbiju"
    public final String type;
    public final String url;
    public final String referer;
    public final String source;
    public final int refreshSeconds; // for still images
    public final long deadSize;      // byte size of the source's "no signal" picture, 0 = unknown
    public final String wait;        // web page with the waiting time ("" = none); used by app 1.0.2 and older lists
    public final String waitBb;      // Balkan Borders page of the crossing ("" = none)
    public final Map<String, String> waitBa; // BorderAlarm pages by the country one is entering
    public final String hours;       // opening hours, when no site gives them ("" = unknown)
    public final boolean custom;

    public Camera(String id, String country, String neighbor, String crossing, String direction,
                  String type, String url, String referer, String source,
                  int refreshSeconds, long deadSize, String wait,
                  String waitBb, Map<String, String> waitBa, String hours, boolean custom) {
        this.id = id;
        this.country = nz(country).toUpperCase();
        this.neighbor = nz(neighbor).toUpperCase();
        this.crossing = nz(crossing);
        this.direction = nz(direction);
        this.type = type == null || type.isEmpty() ? guessType(url) : type;
        this.url = nz(url);
        this.referer = nz(referer);
        this.source = nz(source);
        this.refreshSeconds = refreshSeconds > 0 ? refreshSeconds : 30;
        this.deadSize = deadSize;
        this.wait = nz(wait);
        this.waitBb = nz(waitBb);
        this.waitBa = waitBa;
        this.hours = nz(hours);
        this.custom = custom;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    public static Camera fromJson(JSONObject o, boolean custom) throws JSONException {
        // a crossing without a camera may have no page at all (only its opening hours)
        String url = TYPE_WAIT.equals(o.optString("type")) ? o.optString("url", "") : o.getString("url");
        Map<String, String> ba = new HashMap<>();
        JSONObject pages = o.optJSONObject("waitBa");
        if (pages != null) {
            for (Iterator<String> it = pages.keys(); it.hasNext(); ) {
                String into = it.next();
                ba.put(into, pages.getString(into));
            }
        }
        // "name" is accepted too, for lists written in the first format
        String crossing = o.has("crossing") ? o.getString("crossing") : o.getString("name");
        return new Camera(o.getString("id"),
                o.optString("country", ""),
                o.optString("neighbor", ""),
                crossing,
                o.optString("direction", ""),
                o.optString("type", guessType(url)),
                url,
                o.optString("referer", ""),
                o.optString("source", ""),
                o.optInt("refresh", 30),
                o.optLong("deadSize", 0),
                o.optString("wait", ""),
                o.optString("waitBb", ""),
                Collections.unmodifiableMap(ba),
                o.optString("hours", ""),
                custom);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("country", country);
        o.put("neighbor", neighbor);
        o.put("crossing", crossing);
        o.put("direction", direction);
        o.put("type", type);
        o.put("url", url);
        o.put("referer", referer);
        o.put("source", source);
        o.put("refresh", refreshSeconds);
        if (!wait.isEmpty()) o.put("wait", wait);
        return o;
    }

    /** "Horgoš – SRB ↔ MAĐ" */
    public String headline() {
        if (custom) return "★ " + crossing;
        String pair = Countries.shortName(country)
                + (neighbor.isEmpty() ? "" : " ↔ " + Countries.shortName(neighbor));
        return crossing + " – " + pair;
    }

    /** Group in the picker, e.g. "RS-HU". */
    public String groupKey() {
        return custom ? "*" : country + "-" + neighbor;
    }

    public boolean isWaitOnly() {
        return TYPE_WAIT.equals(type);
    }

    public boolean hasWait() {
        return !wait.isEmpty() || !waitBb.isEmpty() || !waitBa.isEmpty();
    }

    public boolean isImage() {
        return TYPE_IMAGE.equals(type);
    }

    /** Works out the camera type from its web address. */
    public static String guessType(String url) {
        String u = url == null ? "" : url.toLowerCase();
        if (u.contains(".m3u8")) return TYPE_HLS;
        if (u.contains(".jpg") || u.contains(".jpeg") || u.contains(".png")
                || u.contains(".gif") || u.contains(".webp")) return TYPE_IMAGE;
        return TYPE_VIDEO;
    }
}

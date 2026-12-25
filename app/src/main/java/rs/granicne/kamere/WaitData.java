package rs.granicne.kamere;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the waiting time out of the two web pages. No Android screens or network here,
 * so it can be tried out on saved pages.
 *
 * When a page changes its layout, nothing is found and the app says "no data";
 * it never guesses a number.
 */
final class WaitData {

    static final String BALKAN_BORDERS = "Balkan Borders";
    static final String BORDER_ALARM = "BorderAlarm";

    /** One published figure for one direction. */
    static final class Figure {
        final int minutes;
        final boolean upTo;     // "do 30 min"
        final boolean atLeast;  // "30+ min"
        final long time;        // when it was read or reported, 0 = unknown
        final String site;
        final String url;

        Figure(int minutes, boolean upTo, boolean atLeast, long time, String site, String url) {
            this.minutes = minutes;
            this.upTo = upTo;
            this.atLeast = atLeast;
            this.time = time;
            this.site = site;
            this.url = url;
        }

        /** "do 30 min" is what the sources post when they have nothing to report. */
        boolean isGeneral() {
            return upTo && minutes >= 30;
        }

        String text() {
            String s = duration(minutes);
            if (upTo) return "do " + s;
            if (atLeast) return "preko " + s;
            return s;
        }
    }

    private static final Pattern BB_ANSWER = Pattern.compile("data-xp-answer=\"([^\"]*)\"");
    private static final Pattern BB_HOURS =
            Pattern.compile("\"opens\":\"(\\d\\d:\\d\\d)\",\"closes\":\"(\\d\\d:\\d\\d)\"");
    private static final Pattern BA_NOW = Pattern.compile(
            "waitting-time-big\"[^>]*>\\s*<span>\\s*([0-9.]+)\\s*(min|h)\\b");
    private static final Pattern BA_REPORT_TIME = Pattern.compile(
            "class=\"date-time\">\\s*(\\d\\d\\.\\d\\d\\.\\d{4} \\d\\d:\\d\\d)");

    static final TimeZone ZONE = TimeZone.getTimeZone("Europe/Belgrade");

    private WaitData() {
    }

    /** Car waiting time on a Balkan Borders page for entering the given country; null = none. */
    static Figure balkanBorders(String html, String into, String url) {
        Matcher m = BB_ANSWER.matcher(html);
        if (!m.find()) return null;
        try {
            JSONArray cells = new JSONObject(unescape(m.group(1))).optJSONArray("cells");
            if (cells == null) return null;
            for (int i = 0; i < cells.length(); i++) {
                JSONObject c = cells.getJSONObject(i);
                if (!into.equals(c.optString("into")) || !"cars".equals(c.optString("veh"))) continue;
                if (!"figure".equals(c.optString("kind")) || !c.has("minutes")) return null;
                // srcAt: when the border service posted it; asOf: when the site last read it
                long time = isoTime(c.optString("srcAt"));
                if (time == 0) time = isoTime(c.optString("asOf"));
                return new Figure(c.getInt("minutes"), c.optBoolean("bucket"),
                        c.optBoolean("atLeast"), time, BALKAN_BORDERS, url);
            }
        } catch (JSONException ignored) {
            // the page has changed
        }
        return null;
    }

    /** {"07:00", "19:00"} for a crossing that closes at night; null when open 24 h or unknown. */
    static String[] openingHours(String html) {
        Matcher m = BB_HOURS.matcher(html);
        if (!m.find()) return null;
        String[] h = {m.group(1), m.group(2)};
        if (m.find()) return null; // different hours on different days: don't guess
        return "00:00".equals(h[0]) && ("23:59".equals(h[1]) || "00:00".equals(h[1])) ? null : h;
    }

    /** Waiting time on a BorderAlarm page (one page = one direction); null = none. */
    static Figure borderAlarm(String html, String url) {
        Matcher m = BA_NOW.matcher(html);
        if (!m.find()) return null;
        int minutes;
        try {
            double v = Double.parseDouble(m.group(1));
            minutes = (int) Math.round("h".equals(m.group(2)) ? v * 60 : v);
        } catch (NumberFormatException e) {
            return null;
        }
        long time = 0;
        Matcher r = BA_REPORT_TIME.matcher(html); // newest report comes first
        if (r.find()) {
            SimpleDateFormat f = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US);
            f.setTimeZone(ZONE);
            try {
                time = f.parse(r.group(1)).getTime();
            } catch (ParseException ignored) {
            }
        }
        return new Figure(minutes, false, false, time, BORDER_ALARM, url);
    }

    /** "45 min", "2 h", "1 h 30 min" */
    static String duration(int minutes) {
        if (minutes < 60) return minutes + " min";
        int rest = minutes % 60;
        return minutes / 60 + " h" + (rest == 0 ? "" : " " + rest + " min");
    }

    static boolean isOpen(String[] hours, Date now) {
        if (hours == null) return true;
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.US);
        f.setTimeZone(ZONE);
        String t = f.format(now);
        boolean sameDay = hours[0].compareTo(hours[1]) <= 0;
        return sameDay
                ? t.compareTo(hours[0]) >= 0 && t.compareTo(hours[1]) < 0
                : t.compareTo(hours[0]) >= 0 || t.compareTo(hours[1]) < 0;
    }

    private static long isoTime(String s) {
        if (s == null || s.length() < 19) return 0;
        // always UTC: "2026-12-25T13:18:44+00:00" or "2026-12-25T09:37:11.000Z"
        if (!s.endsWith("Z") && !s.endsWith("+00:00")) return 0;
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        try {
            return f.parse(s.substring(0, 19)).getTime();
        } catch (ParseException e) {
            return 0;
        }
    }

    private static String unescape(String s) {
        return s.replace("&quot;", "\"").replace("&#34;", "\"").replace("&#39;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }

    // ---------- choosing between the two sites ----------

    /** One line on the screen: one direction and its figure (null = no data). */
    static final class Row {
        final String from; // country codes; "" when the direction is not known
        final String into;
        final Figure figure;

        Row(String from, String into, Figure figure) {
            this.from = from;
            this.into = into;
            this.figure = figure;
        }
    }

    static final class Result {
        final List<Row> rows = new ArrayList<>();
        String[] hours;
        boolean failed; // a page could not be downloaded
    }

    /**
     * A concrete figure from Balkan Borders wins. When it has none, or only the general
     * "do 30 min", a recent BorderAlarm report is more useful. The general figure is the last resort.
     */
    static Figure choose(Figure bb, Figure ba) {
        if (bb != null && !bb.isGeneral()) return bb;
        return ba != null ? ba : bb;
    }
}

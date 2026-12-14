package rs.granicne.kamere;

import java.util.HashMap;
import java.util.Map;

/** Country names and flags. */
public final class Countries {

    private static final Map<String, String[]> NAMES = new HashMap<>();

    static {
        put("RS", "Srbija", "SRB");
        put("BA", "BiH", "BIH");
        put("HR", "Hrvatska", "HRV");
        put("HU", "Mađarska", "MAĐ");
        put("RO", "Rumunija", "RUM");
        put("BG", "Bugarska", "BUG");
        put("MK", "S. Makedonija", "MKD");
        put("ME", "Crna Gora", "CG");
        put("GR", "Grčka", "GRČ");
        put("XK", "Kosovo", "KOS");
        put("AL", "Albanija", "ALB");
        put("MD", "Moldavija", "MDA");
        put("UA", "Ukrajina", "UKR");
        put("SI", "Slovenija", "SLO");
        put("AT", "Austrija", "AUT");
        put("TR", "Turska", "TUR");
    }

    private static void put(String code, String name, String shortName) {
        NAMES.put(code, new String[]{name, shortName});
    }

    private Countries() {
    }

    public static String name(String code) {
        String[] n = NAMES.get(code);
        return n != null ? n[0] : code;
    }

    public static String shortName(String code) {
        String[] n = NAMES.get(code);
        return n != null ? n[1] : code;
    }

    /** Two-letter country code to a flag emoji. Kosovo has no flag emoji, so it gets a plain one. */
    public static String flag(String code) {
        if (code == null || code.length() != 2) return "";
        String c = code.toUpperCase();
        if ("XK".equals(c)) return "🏳️";
        char a = c.charAt(0), b = c.charAt(1);
        if (a < 'A' || a > 'Z' || b < 'A' || b > 'Z') return "";
        int base = 0x1F1E6;
        return new String(Character.toChars(base + (a - 'A')))
                + new String(Character.toChars(base + (b - 'A')));
    }
}

package com.ironpulse.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.ironpulse.model.Mod;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads, checks and combines mods. Mods come from strangers, so everything is
 * checked here before the app uses it. No Android imports: unit-tested on the JVM.
 */
public final class ModFile {
    /** Highest file format this version understands. */
    public static final int FORMAT = 1;
    public static final int MAX_BYTES = 256 * 1024;

    /** Every feature that can be on the bar, renamed or given an icon. */
    public static final List<String> FEATURES = Arrays.asList(
            "today", "progress", "food", "body", "cardio", "prs", "awards", "check", "mods");

    /** Style option → its choices, the app's own look first. */
    public static final Map<String, List<String>> STYLES = new LinkedHashMap<>();
    /** Page → its sections in the app's own order. */
    public static final Map<String, List<String>> PAGES = new LinkedHashMap<>();
    /** Pages a mod can replace with its own HTML. */
    public static final List<String> SCREENS = Collections.singletonList("today");
    /** The settings inside an .html mod: the same JSON as any other mod. */
    private static final Pattern SETTINGS = Pattern.compile(
            "<script\\b[^>]*\\bid=[\"']mod[\"'][^>]*>(.*?)</script>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    /** Sections a mod can move but not hide: without them you couldn't log or fix anything. */
    private static final Map<String, List<String>> REQUIRED = new LinkedHashMap<>();
    static {
        STYLES.put("font", Arrays.asList("default", "condensed", "serif", "mono", "casual"));
        STYLES.put("corners", Arrays.asList("soft", "square", "round"));
        STYLES.put("spacing", Arrays.asList("normal", "compact", "roomy"));
        STYLES.put("cards", Arrays.asList("filled", "outlined"));
        STYLES.put("headline", Arrays.asList("gradient", "solid", "plain"));
        STYLES.put("bar", Arrays.asList("floating", "full"));
        STYLES.put("barPosition", Arrays.asList("bottom", "top"));
        STYLES.put("barNames", Arrays.asList("show", "hide"));

        PAGES.put("today", Arrays.asList("headline", "week", "exercises"));
        PAGES.put("progress", Arrays.asList("lift", "calendar"));
        PAGES.put("food", Arrays.asList("rings", "calories", "quickadd", "log", "targets"));
        PAGES.put("body", Arrays.asList("chart", "goal", "entries"));
        PAGES.put("cardio", Arrays.asList("stats", "entries"));

        REQUIRED.put("today", Collections.singletonList("exercises"));
        REQUIRED.put("food", Arrays.asList("quickadd", "log"));
        REQUIRED.put("body", Collections.singletonList("entries"));
        REQUIRED.put("cardio", Collections.singletonList("entries"));
    }

    /** The app's own colours, in {@link #colours} order; used where a mod leaves one out. */
    private static final String[] DARK  = {"#0A0C10", "#151A22", "#1B212B", "#10141B", "#EEF1F5", "#6B7686", "#232A36"};
    private static final String[] LIGHT = {"#F4F5F7", "#FFFFFF", "#E0E4EA", "#E8EBF0", "#1A1E2C", "#5A6880", "#C0CAD6"};
    private static final String ACCENT = "#3EE08F";

    private ModFile() {}

    /** The message is shown to the user as is. */
    public static class BadMod extends Exception {
        BadMod(String message) { super(message); }
    }

    /** Reads a .json mod, or an .html one: a Today screen with its settings inside. */
    public static Mod parse(String text) throws BadMod {
        String json = text, html = null;
        if (text.replace("\uFEFF", "").trim().startsWith("<")) {
            Matcher found = SETTINGS.matcher(text);
            if (!found.find()) throw new BadMod("This web page isn't a mod: it has no settings block. See the guide.");
            json = found.group(1);
            html = text;
        }
        Mod m;
        try { m = new Gson().fromJson(json, Mod.class); }
        catch (JsonParseException e) { throw new BadMod("This isn't a mod file, or it has a typo in it."); }
        if (m != null && html != null) m.screens = new LinkedHashMap<>(Collections.singletonMap("today", html));
        check(m);
        return m;
    }

    /** The shareable file: everything except this phone's on/off state. */
    public static String toJson(Mod m) {
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        JsonObject o = gson.toJsonTree(m).getAsJsonObject();
        o.remove("enabled");
        return gson.toJson(o);
    }

    public static void check(Mod m) throws BadMod {
        if (m == null || m.format < 1) throw new BadMod("This isn't a mod file.");
        if (m.format > FORMAT) throw new BadMod("This mod needs a newer version of the app.");
        if (m.id == null || !m.id.matches("[a-z0-9][a-z0-9-]{1,59}"))
            throw new BadMod("The mod's id must be lower-case letters, numbers and dashes.");
        text(m.name, 60, "The mod's name");
        optional(m.author, 60, "The author");
        optional(m.version, 20, "The version");
        optional(m.description, 500, "The description");
        if (m.theme != null) checkTheme(m.theme);
        if (m.style != null)
            for (Map.Entry<String, String> e : m.style.entrySet()) {
                known(e.getKey(), STYLES.keySet(), "style option");
                known(e.getValue(), STYLES.get(e.getKey()), "choice for \"" + e.getKey() + "\"");
            }
        if (m.tabs != null) checkList(m.tabs, FEATURES, "tab");
        if (m.labels != null)
            for (Map.Entry<String, String> e : m.labels.entrySet()) {
                known(e.getKey(), FEATURES, "tab");
                text(e.getValue(), 24, "The name for \"" + e.getKey() + "\"");
            }
        if (m.icons != null)
            for (Map.Entry<String, String> e : m.icons.entrySet()) {
                known(e.getKey(), FEATURES, "tab");
                text(e.getValue(), 8, "The icon for \"" + e.getKey() + "\""); // one emoji can be 8 chars long
            }
        if (m.pages != null)
            for (Map.Entry<String, List<String>> e : m.pages.entrySet()) {
                known(e.getKey(), PAGES.keySet(), "page");
                checkList(e.getValue(), PAGES.get(e.getKey()), "section on \"" + e.getKey() + "\"");
            }
        if (m.screens != null)
            for (Map.Entry<String, String> e : m.screens.entrySet()) {
                known(e.getKey(), SCREENS, "page a mod can replace");
                text(e.getValue(), MAX_BYTES, "The screen for \"" + e.getKey() + "\"");
            }
        if (contents(m).isEmpty()) throw new BadMod("This mod doesn't change anything.");
    }

    private static boolean empty(Map<?, ?> x) { return x == null || x.isEmpty(); }

    private static void known(String s, java.util.Collection<String> allowed, String what) throws BadMod {
        if (s == null || !allowed.contains(s))
            throw new BadMod("\"" + s + "\" isn't a " + what + ". Use one of: " + String.join(", ", allowed) + ".");
    }

    private static void checkList(List<String> list, List<String> allowed, String what) throws BadMod {
        if (list == null || list.isEmpty()) throw new BadMod("List at least one " + what + ".");
        for (String s : list) known(s, allowed, what);
        if (new HashSet<>(list).size() != list.size()) throw new BadMod("The same " + what + " is listed twice.");
    }

    private static void text(String s, int max, String what) throws BadMod {
        if (s == null || s.trim().isEmpty()) throw new BadMod(what + " is missing.");
        optional(s, max, what);
    }

    private static void optional(String s, int max, String what) throws BadMod {
        if (s != null && s.length() > max) throw new BadMod(what + " is too long (" + max + " characters at most).");
    }

    // ── Theme ────────────────────────────────────────────────────────────────

    /** background, card, panel, field, text, mutedText, border: the mod's own, else the app's. */
    public static int[] colours(Mod.Theme t, boolean dark) {
        Mod.Palette p = dark ? t.dark : t.light;
        String[] own = p == null ? new String[7]
                : new String[]{p.background, p.card, p.panel, p.field, p.text, p.mutedText, p.border};
        int[] out = new int[7];
        for (int i = 0; i < 7; i++) out[i] = rgb(own[i] != null ? own[i] : (dark ? DARK : LIGHT)[i]);
        return out;
    }

    public static int accent(Mod.Theme t) { return rgb(t.accent != null ? t.accent : ACCENT); }

    /** Darker accent, for gradients and for buttons on light dialogs. */
    public static int accentDark(Mod.Theme t) {
        int c = accent(t);
        return 0xFF000000 | (c >> 16 & 255) * 70 / 100 << 16 | (c >> 8 & 255) * 70 / 100 << 8 | (c & 255) * 70 / 100;
    }

    /** Near-black or white, whichever is easier to read on the accent. */
    public static int onAccent(Mod.Theme t) {
        int black = 0xFF04140C, white = 0xFFFFFFFF, c = accent(t);
        return contrast(black, c) >= contrast(white, c) ? black : white;
    }

    private static int rgb(String hex) { return 0xFF000000 | Integer.parseInt(hex.substring(1), 16); }

    /**
     * Unreadable colours are refused: with the text hidden, there would be no
     * way to find the switch that turns the mod off again.
     */
    private static void checkTheme(Mod.Theme t) throws BadMod {
        colour(t.accent);
        for (Mod.Palette p : new Mod.Palette[]{t.dark, t.light})
            if (p != null)
                for (String c : new String[]{p.background, p.card, p.panel, p.field, p.text, p.mutedText, p.border}) colour(c);
        for (boolean dark : new boolean[]{true, false}) {
            int[] c = colours(t, dark);
            String mode = dark ? "dark" : "light";
            for (int surface = 0; surface < 4; surface++)
                if (contrast(c[4], c[surface]) < 4.5)
                    throw new BadMod("The text would be too hard to read in " + mode + " mode.");
            for (int surface = 0; surface < 2; surface++) {
                if (contrast(c[5], c[surface]) < 3)
                    throw new BadMod("The muted text would be too hard to read in " + mode + " mode.");
                if (contrast(accent(t), c[surface]) < 1.5)
                    throw new BadMod("The accent colour wouldn't show up in " + mode + " mode.");
            }
        }
    }

    private static void colour(String c) throws BadMod {
        if (c != null && !c.matches("#[0-9a-fA-F]{6}"))
            throw new BadMod("Colours must look like #3EE08F.");
    }

    /** WCAG contrast ratio, 1 to 21. */
    static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static double luminance(int c) {
        return 0.2126 * linear(c >> 16 & 255) + 0.7152 * linear(c >> 8 & 255) + 0.0722 * linear(c & 255);
    }

    private static double linear(int channel) {
        double s = channel / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    // ── What the switched-on mods add up to (later in the list wins) ─────────

    /** The mod whose theme is showing, or null for the app's own look. */
    public static Mod themeMod(List<Mod> mods) {
        Mod found = null;
        for (Mod m : mods) if (m.enabled && m.theme != null) found = m;
        return found;
    }

    /** The mod that decides the bottom bar, or null. */
    public static Mod tabsMod(List<Mod> mods) {
        Mod found = null;
        for (Mod m : mods) if (m.enabled && m.tabs != null) found = m;
        return found;
    }

    /** The choice for one of {@link #STYLES}. */
    public static String style(List<Mod> mods, String option) {
        String out = STYLES.get(option).get(0);
        for (Mod m : mods) if (m.enabled && m.style != null && m.style.containsKey(option)) out = m.style.get(option);
        return out;
    }

    public static String label(List<Mod> mods, String featureId, String fallback) {
        String out = fallback;
        for (Mod m : mods) if (m.enabled && m.labels != null && m.labels.containsKey(featureId)) out = m.labels.get(featureId);
        return out;
    }

    /** An emoji or symbol, or null for the app's own icon. */
    public static String icon(List<Mod> mods, String featureId) {
        String out = null;
        for (Mod m : mods) if (m.enabled && m.icons != null && m.icons.containsKey(featureId)) out = m.icons.get(featureId);
        return out;
    }

    /** The mod whose own screen replaces a page, or null. */
    public static Mod screenMod(List<Mod> mods, String page) {
        Mod found = null;
        for (Mod m : mods) if (m.enabled && m.screens != null && m.screens.containsKey(page)) found = m;
        return found;
    }

    /** The sections to show on a page, in order. Required ones a mod left out go last. */
    public static List<String> sections(List<Mod> mods, String page) {
        List<String> out = new ArrayList<>(PAGES.get(page));
        for (Mod m : mods) if (m.enabled && m.pages != null && m.pages.containsKey(page)) out = new ArrayList<>(m.pages.get(page));
        for (String r : REQUIRED.getOrDefault(page, Collections.emptyList())) if (!out.contains(r)) out.add(r);
        return out;
    }

    // ── Changes to the list ──────────────────────────────────────────────────

    /** Adds a mod switched on, replacing an older copy with the same id. */
    public static void install(List<Mod> mods, Mod m) {
        mods.removeIf(old -> old.id.equals(m.id));
        m.enabled = true;
        mods.add(m);
    }

    /** Switching a mod on also moves it last, so the newest choice wins. */
    public static void setEnabled(List<Mod> mods, Mod m, boolean on) {
        m.enabled = on;
        if (on && mods.remove(m)) mods.add(m);
    }

    public static boolean anyOn(List<Mod> mods) {
        for (Mod m : mods) if (m.enabled) return true;
        return false;
    }

    /** Short summary, e.g. "colours, style, page layouts". */
    public static String contents(Mod m) {
        List<String> parts = new ArrayList<>();
        if (m.theme != null) parts.add("colours");
        if (!empty(m.style)) parts.add("style");
        if (m.tabs != null) parts.add("bottom bar");
        if (!empty(m.labels)) parts.add("tab names");
        if (!empty(m.icons)) parts.add("icons");
        if (!empty(m.pages)) parts.add("page layouts");
        if (!empty(m.screens)) parts.add("its own Today screen");
        return String.join(", ", parts);
    }
}

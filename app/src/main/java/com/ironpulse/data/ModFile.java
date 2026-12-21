package com.ironpulse.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.ironpulse.model.Food;
import com.ironpulse.model.Mod;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads, checks and combines mods. Mods come from strangers, so everything is
 * checked here before the app uses it. No Android imports: unit-tested on the JVM.
 */
public final class ModFile {
    /** Highest file format this version understands. */
    public static final int FORMAT = 1;
    public static final int MAX_BYTES = 256 * 1024;
    private static final int MAX_WORKOUTS = 50, MAX_EXERCISES = 30, MAX_FOODS = 200;

    /** The app's own colours, in {@link #colours} order; used where a mod leaves one out. */
    private static final String[] DARK  = {"#0A0C10", "#151A22", "#1B212B", "#10141B", "#EEF1F5", "#6B7686", "#232A36"};
    private static final String[] LIGHT = {"#F4F5F7", "#FFFFFF", "#E0E4EA", "#E8EBF0", "#1A1E2C", "#5A6880", "#C0CAD6"};
    private static final String ACCENT = "#3EE08F";

    private ModFile() {}

    /** The message is shown to the user as is. */
    public static class BadMod extends Exception {
        BadMod(String message) { super(message); }
    }

    public static Mod parse(String json) throws BadMod {
        Mod m;
        try { m = new Gson().fromJson(json, Mod.class); }
        catch (JsonParseException e) { throw new BadMod("This isn't a mod file, or it has a typo in it."); }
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
        if (m.labels != null)
            for (Map.Entry<String, String> e : m.labels.entrySet()) text(e.getValue(), 24, "Tab name \"" + e.getKey() + "\"");
        if (m.workouts != null) {
            if (m.workouts.size() > MAX_WORKOUTS) throw new BadMod("A mod can have at most " + MAX_WORKOUTS + " workouts.");
            for (Mod.Workout w : m.workouts) checkWorkout(w);
        }
        if (m.foods != null) {
            if (m.foods.size() > MAX_FOODS) throw new BadMod("A mod can have at most " + MAX_FOODS + " foods.");
            for (Food f : m.foods) {
                if (f == null) throw new BadMod("There's an empty food in the list.");
                text(f.getName(), 60, "A food's name");
                for (int i = 0; i < 4; i++) range(f.macro(i), 0, 10000, "The numbers for \"" + f.getName() + "\"");
            }
        }
        if (m.theme == null && empty(m.labels) && empty(m.workouts) && empty(m.foods))
            throw new BadMod("This mod doesn't change anything.");
    }

    private static boolean empty(Map<?, ?> x) { return x == null || x.isEmpty(); }
    private static boolean empty(List<?> x) { return x == null || x.isEmpty(); }

    private static void checkWorkout(Mod.Workout w) throws BadMod {
        if (w == null) throw new BadMod("There's an empty workout in the list.");
        text(w.name, 60, "A workout's name");
        if (empty(w.exercises) || w.exercises.size() > MAX_EXERCISES)
            throw new BadMod("\"" + w.name + "\" needs 1 to " + MAX_EXERCISES + " exercises.");
        for (Mod.Exercise e : w.exercises) {
            if (e == null) throw new BadMod("\"" + w.name + "\" has an empty exercise.");
            text(e.name, 60, "An exercise's name in \"" + w.name + "\"");
            range(e.weightKg, 0, 1000, "The weight for \"" + e.name + "\"");
            range(e.sets, 1, 20, "Sets for \"" + e.name + "\"");
            range(e.reps, 1, 200, "Reps for \"" + e.name + "\"");
            range(e.restSeconds, 1, 3600, "Rest for \"" + e.name + "\"");
        }
    }

    private static void text(String s, int max, String what) throws BadMod {
        if (s == null || s.trim().isEmpty()) throw new BadMod(what + " is missing.");
        optional(s, max, what);
    }

    private static void optional(String s, int max, String what) throws BadMod {
        if (s != null && s.length() > max) throw new BadMod(what + " is too long (" + max + " characters at most).");
    }

    private static void range(double v, double min, double max, String what) throws BadMod {
        if (!(v >= min && v <= max)) // also catches NaN
            throw new BadMod(what + String.format(Locale.US, " must be between %.0f and %.0f.", min, max));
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

    public static String label(List<Mod> mods, String featureId, String fallback) {
        String out = fallback;
        for (Mod m : mods)
            if (m.enabled && m.labels != null && m.labels.get(featureId) != null) out = m.labels.get(featureId);
        return out;
    }

    /** Workouts in the shape of {@link AppRepository#customSplits}: name, then "exercise|kg|setsxreps|rest". */
    public static List<List<String>> templates(List<Mod> mods) {
        List<List<String>> out = new ArrayList<>();
        for (Mod m : mods) {
            if (!m.enabled || m.workouts == null) continue;
            for (Mod.Workout w : m.workouts) {
                List<String> t = new ArrayList<>(Collections.singletonList(w.name));
                for (Mod.Exercise e : w.exercises)
                    t.add(e.name.replace("|", "/") + "|" + plain(e.weightKg) + "|" + e.sets + "x" + e.reps + "|" + e.restSeconds);
                out.add(t);
            }
        }
        return out;
    }

    /** As the exercise parser expects: empty for bodyweight, and never "1.0E-4". */
    private static String plain(double kg) { return kg == 0 ? "" : java.math.BigDecimal.valueOf(kg).toPlainString(); }

    public static List<Food> foods(List<Mod> mods) {
        List<Food> out = new ArrayList<>();
        for (Mod m : mods) if (m.enabled && m.foods != null) out.addAll(m.foods);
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

    /** Short summary, e.g. "theme, 3 workouts". */
    public static String contents(Mod m) {
        List<String> parts = new ArrayList<>();
        if (m.theme != null) parts.add("theme");
        if (!empty(m.labels)) parts.add("tab names");
        if (!empty(m.workouts)) parts.add(count(m.workouts.size(), "workout"));
        if (!empty(m.foods)) parts.add(count(m.foods.size(), "food"));
        return String.join(", ", parts);
    }

    private static String count(int n, String what) { return n + " " + what + (n == 1 ? "" : "s"); }

    /** Builds a mod from the user's saved templates and foods. No logs, weights or history go in. */
    public static Mod fromSaved(String name, String author, List<List<String>> templates, List<Food> foods) throws BadMod {
        Mod m = new Mod();
        m.format = FORMAT;
        m.name = name.trim();
        m.author = author.trim().isEmpty() ? null : author.trim();
        m.version = "1.0";
        String slug = (m.name + (m.author == null ? "" : "-" + m.author)).toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (slug.length() < 2) slug = "mod-" + Integer.toHexString(m.name.hashCode());
        m.id = slug.substring(0, Math.min(60, slug.length()));
        m.workouts = new ArrayList<>();
        for (List<String> t : templates) {
            Mod.Workout w = new Mod.Workout();
            w.name = t.get(0);
            w.exercises = new ArrayList<>();
            for (String line : t.subList(1, t.size())) {
                String[] p = line.split("\\|");
                if (p.length < 4) continue;
                com.ironpulse.model.ExerciseData ex = new com.ironpulse.model.ExerciseData(p[0], p[1], p[2], 0);
                Mod.Exercise e = new Mod.Exercise();
                e.name = ex.getName();
                e.weightKg = ex.getWeightKg();
                e.sets = ex.getSets();
                e.reps = ex.getRepsPerSet();
                try { e.restSeconds = Math.max(1, Integer.parseInt(p[3].trim())); } catch (NumberFormatException x) { e.restSeconds = 90; }
                w.exercises.add(e);
            }
            if (!w.exercises.isEmpty()) m.workouts.add(w);
        }
        m.foods = new ArrayList<>(foods);
        check(m);
        return m;
    }
}

package com.ironpulse.ui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import com.google.android.material.color.ColorResourcesOverride;
import com.ironpulse.R;
import com.ironpulse.data.AppRepository;
import com.ironpulse.data.ModFile;
import com.ironpulse.model.Mod;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Applies the switched-on mods' colours and style to an activity. */
final class ModTheme {
    private static final int[] DARK = {R.color.bg_dark, R.color.card_bg, R.color.panel_dark, R.color.field_bg,
            R.color.text_primary, R.color.text_muted, R.color.border};
    private static final int[] LIGHT = {R.color.bg_light, R.color.card_bg_light, R.color.panel_light, R.color.field_bg_light,
            R.color.text_primary_light, R.color.text_muted_light, R.color.border_light};

    private ModTheme() {}

    /** Swapping colour resources needs Android 11; older phones keep the normal look. */
    static boolean supported() { return Build.VERSION.SDK_INT >= 30; }

    /**
     * Sets the light or dark theme with any mod colours. Call before super.onCreate.
     * ColorResourcesOverride is the class behind Material's dynamic colours. It isn't
     * public API, so check this still works whenever the Material version changes.
     */
    @SuppressLint("RestrictedApi")
    static void apply(Activity a, AppRepository repo) {
        Mod m = ModFile.themeMod(repo.mods);
        if (m != null && supported()) {
            Map<Integer, Integer> c = new HashMap<>();
            put(c, DARK, ModFile.colours(m.theme, true));
            put(c, LIGHT, ModFile.colours(m.theme, false));
            c.put(R.color.panel_mid, c.get(R.color.panel_dark));
            c.put(R.color.streak_track_light, c.get(R.color.panel_light));
            c.put(R.color.accent, ModFile.accent(m.theme));
            c.put(R.color.accent_dark, ModFile.accentDark(m.theme));
            c.put(R.color.on_accent, ModFile.onAccent(m.theme));
            ColorResourcesOverride override = ColorResourcesOverride.getInstance();
            if (override != null) override.applyIfPossible(a, c);
        }
        int theme = repo.darkMode ? R.style.Theme_IronPulse : R.style.Theme_IronPulse_Light;
        a.setTheme(theme);
        // The override applies a Material 3 overlay. setTheme does nothing when the theme
        // is already the manifest's (dark), so put ours back on top explicitly.
        a.getTheme().applyStyle(theme, true);
        for (String option : ModFile.STYLES.keySet()) {
            int overlay = overlay(option, ModFile.style(repo.mods, option));
            if (overlay != 0) a.getTheme().applyStyle(overlay, true);
        }
    }

    /** The theme overlay for a style choice; 0 for the app's own look and for the bar (see MainActivity). */
    private static int overlay(String option, String choice) {
        switch (option + "/" + choice) {
            case "font/condensed":  return R.style.Mod_Font_Condensed;
            case "font/serif":      return R.style.Mod_Font_Serif;
            case "font/mono":       return R.style.Mod_Font_Mono;
            case "font/casual":     return R.style.Mod_Font_Casual;
            case "corners/square":  return R.style.Mod_Corners_Square;
            case "corners/round":   return R.style.Mod_Corners_Round;
            case "spacing/compact": return R.style.Mod_Spacing_Compact;
            case "spacing/roomy":   return R.style.Mod_Spacing_Roomy;
            case "cards/outlined":  return R.style.Mod_Cards_Outlined;
            case "headline/solid":  return R.style.Mod_Headline_Solid;
            case "headline/plain":  return R.style.Mod_Headline_Plain;
            default:                return 0;
        }
    }

    /** A size from the theme, in pixels. */
    static int dimen(Context c, int attr) {
        TypedValue tv = new TypedValue();
        return c.getTheme().resolveAttribute(attr, tv, true)
                ? TypedValue.complexToDimensionPixelSize(tv.data, c.getResources().getDisplayMetrics()) : 0;
    }

    /** The theme's font, for text drawn on a canvas (text views pick it up themselves). */
    static Typeface font(Context c, int style) {
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.fontFamily, tv, true);
        return Typeface.create(tv.string == null ? null : tv.string.toString(), style);
    }

    /**
     * Puts a page's sections in the given order and leaves out the rest.
     * {@code views} maps each section to its views, which share one parent.
     */
    static void arrange(ViewGroup parent, List<String> order, Map<String, View[]> views) {
        int at = parent.getChildCount();
        for (View[] section : views.values())
            for (View v : section) at = Math.min(at, parent.indexOfChild(v));
        for (View[] section : views.values()) for (View v : section) parent.removeView(v);
        for (String id : order) for (View v : views.get(id)) parent.addView(v, at++);
    }

    /** Lifts the + button over its list, so it doesn't cover sections a mod puts below the list. */
    static void keepOnList(View button, View list) {
        ViewGroup page = (ViewGroup) list.getParent();
        page.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int end = list.getBottom();
            for (int i = page.indexOfChild(list) + 1; i < page.getChildCount(); i++)
                if (page.getChildAt(i).getVisibility() != View.GONE) end = page.getChildAt(i).getBottom();
            button.setTranslationY(list.getVisibility() == View.GONE ? 0 : list.getBottom() - end);
        });
    }

    private static void put(Map<Integer, Integer> out, int[] ids, int[] colours) {
        for (int i = 0; i < ids.length; i++) out.put(ids[i], colours[i]);
    }
}

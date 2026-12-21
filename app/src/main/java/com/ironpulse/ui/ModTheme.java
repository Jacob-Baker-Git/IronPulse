package com.ironpulse.ui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Build;
import com.google.android.material.color.ColorResourcesOverride;
import com.ironpulse.R;
import com.ironpulse.data.AppRepository;
import com.ironpulse.data.ModFile;
import com.ironpulse.model.Mod;
import java.util.HashMap;
import java.util.Map;

/** Puts the active mod's colours in place of the app's colour resources. */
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
    }

    private static void put(Map<Integer, Integer> out, int[] ids, int[] colours) {
        for (int i = 0; i < ids.length; i++) out.put(ids[i], colours[i]);
    }
}

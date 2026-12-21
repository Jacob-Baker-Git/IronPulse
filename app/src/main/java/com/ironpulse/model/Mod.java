package com.ironpulse.model;

import java.util.List;
import java.util.Map;

/**
 * A mod: a file that changes how the app looks and is laid out. Everything is plain
 * data except {@link #screens}, which only ever runs sealed off (ui/ModScreen). Field names are the public file format (docs/MODS.md), so don't rename
 * them. Only use one that has been through {@link com.ironpulse.data.ModFile#check}.
 */
public class Mod {
    public int format;
    public String id, name, author, version, description;
    public Theme theme;
    /** Option → choice; see {@link com.ironpulse.data.ModFile#STYLES}. */
    public Map<String, String> style;
    /** Feature ids on the bottom bar, in order. */
    public List<String> tabs;
    /** Feature id → the name shown on its tab. */
    public Map<String, String> labels;
    /** Feature id → an emoji or symbol used as its icon. */
    public Map<String, String> icons;
    /** Page → its sections in order; sections left out are hidden. */
    public Map<String, List<String>> pages;
    /** Page → HTML that replaces it. */
    public Map<String, String> screens;
    /** App state, not part of a shared file. */
    public boolean enabled;

    /** Colours are "#RRGGBB"; anything left out keeps the app's own colour. */
    public static class Theme {
        public String accent;
        public Palette dark, light;
    }

    public static class Palette {
        public String background, card, panel, field, text, mutedText, border;
    }
}

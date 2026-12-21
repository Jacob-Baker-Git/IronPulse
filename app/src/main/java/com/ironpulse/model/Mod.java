package com.ironpulse.model;

import java.util.List;
import java.util.Map;

/**
 * A mod: a JSON file of colours, tab names, workouts and foods. Data only, never
 * code. Field names are the public file format (docs/MODS.md), so don't rename them.
 * Only use one that has been through {@link com.ironpulse.data.ModFile#check}.
 */
public class Mod {
    public int format;
    public String id, name, author, version, description;
    public Theme theme;
    /** Feature id → the name shown on its tab. */
    public Map<String, String> labels;
    public List<Workout> workouts;
    public List<Food> foods;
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

    public static class Workout {
        public String name;
        public List<Exercise> exercises;
    }

    public static class Exercise {
        public String name;
        /** 0 = bodyweight. */
        public double weightKg;
        public int sets, reps, restSeconds;
    }
}

package com.ironpulse.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.ironpulse.model.ExerciseData;
import com.ironpulse.model.WorkoutPack;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Turns saved workout templates into a file to share, and back. Templates are in the
 * shape of {@link AppRepository#customSplits}: name, then "exercise|kg|setsxreps|rest".
 * No Android imports: unit-tested on the JVM.
 */
public final class WorkoutFile {
    private static final int FORMAT = 1, MAX_WORKOUTS = 50, MAX_EXERCISES = 30;

    private WorkoutFile() {}

    /** The message is shown to the user as is. */
    public static class BadFile extends Exception {
        BadFile(String message) { super(message); }
    }

    public static String toJson(List<List<String>> templates) {
        WorkoutPack pack = new WorkoutPack();
        pack.type = "workouts";
        pack.format = FORMAT;
        pack.workouts = new ArrayList<>();
        for (List<String> t : templates) {
            WorkoutPack.Workout w = new WorkoutPack.Workout();
            w.name = t.get(0);
            w.exercises = new ArrayList<>();
            for (String line : t.subList(1, t.size())) {
                String[] p = line.split("\\|");
                if (p.length < 4) continue;
                ExerciseData ex = new ExerciseData(p[0], p[1], p[2], 0);
                WorkoutPack.Exercise e = new WorkoutPack.Exercise();
                e.name = ex.getName();
                e.weightKg = ex.getWeightKg();
                e.sets = ex.getSets();
                e.reps = ex.getRepsPerSet();
                try { e.restSeconds = Math.max(1, Integer.parseInt(p[3].trim())); }
                catch (NumberFormatException x) { e.restSeconds = 90; }
                w.exercises.add(e);
            }
            if (!w.exercises.isEmpty()) pack.workouts.add(w);
        }
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(pack);
    }

    /** Reads templates from a file someone shared; everything is checked first. */
    public static List<List<String>> parse(String json) throws BadFile {
        WorkoutPack pack;
        try { pack = new Gson().fromJson(json, WorkoutPack.class); }
        catch (JsonParseException e) { throw new BadFile("This isn't a workout file."); }
        if (pack == null || !"workouts".equals(pack.type) || pack.workouts == null || pack.workouts.isEmpty())
            throw new BadFile("This isn't a workout file.");
        if (pack.format > FORMAT) throw new BadFile("This file needs a newer version of the app.");
        if (pack.workouts.size() > MAX_WORKOUTS) throw new BadFile("A file can have at most " + MAX_WORKOUTS + " workouts.");
        List<List<String>> out = new ArrayList<>();
        for (WorkoutPack.Workout w : pack.workouts) {
            if (w == null) throw new BadFile("There's an empty workout in the file.");
            name(w.name, "A workout");
            if (w.exercises == null || w.exercises.isEmpty() || w.exercises.size() > MAX_EXERCISES)
                throw new BadFile("\"" + w.name + "\" needs 1 to " + MAX_EXERCISES + " exercises.");
            List<String> t = new ArrayList<>(Collections.singletonList(w.name));
            for (WorkoutPack.Exercise e : w.exercises) {
                if (e == null) throw new BadFile("\"" + w.name + "\" has an empty exercise.");
                name(e.name, "An exercise in \"" + w.name + "\"");
                range(e.weightKg, 0, 1000, "The weight", e);
                range(e.sets, 1, 100, "Sets", e);
                range(e.reps, 1, 1000, "Reps", e);
                range(e.restSeconds, 1, 7200, "Rest", e);
                // As the exercise parser expects: empty for bodyweight, and never "1.0E-4"
                String kg = e.weightKg == 0 ? "" : BigDecimal.valueOf(e.weightKg).toPlainString();
                t.add(e.name.replace("|", "/") + "|" + kg + "|" + e.sets + "x" + e.reps + "|" + e.restSeconds);
            }
            out.add(t);
        }
        return out;
    }

    private static void name(String s, String what) throws BadFile {
        if (s == null || s.trim().isEmpty()) throw new BadFile(what + " has no name.");
        if (s.length() > 100) throw new BadFile(what + " has a name over 100 characters.");
    }

    private static void range(double v, double min, double max, String what, WorkoutPack.Exercise e) throws BadFile {
        if (!(v >= min && v <= max)) // also catches NaN
            throw new BadFile(what + " for \"" + e.name + "\""
                    + String.format(Locale.US, " must be between %.0f and %.0f.", min, max));
    }
}

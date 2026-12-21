package com.ironpulse.data;

import com.ironpulse.model.ExerciseData;
import com.ironpulse.model.SetLog;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Pure rules for what was planned, done and logged — no Android dependencies, so
 * they're unit-testable on the JVM.
 */
public final class TrainingLog {
    private TrainingLog() {}

    public static List<ExerciseData> plannedOn(Collection<ExerciseData> exercises, LocalDate date) {
        List<ExerciseData> out = new ArrayList<>();
        for (ExerciseData ex : exercises) if (ex.isScheduledOn(date)) out.add(ex);
        return out;
    }

    /**
     * Whether a day counts as trained. The plan only holds exercises that still
     * exist, so a past day whose exercises were all deleted since is judged by its
     * record alone — changing programme must not wipe the streak.
     */
    public static boolean isComplete(List<ExerciseData> planned, List<ExerciseData> done, boolean isPast) {
        if (planned.isEmpty()) return isPast && !done.isEmpty();
        return done.containsAll(planned);
    }

    // ── completed.json entries: name|addedDate|weight|reps|restSeconds|id ────

    public static String encode(ExerciseData ex) {
        return ex.getName().replace("|", "/") + "|" + ex.getAddedDate() + "|"
                + (ex.isBodyweight() ? "BW" : ex.getWeight()) + "|" + ex.getReps() + "|"
                + ex.getRestSeconds() + "|" + ex.getId();
    }

    /**
     * Rebuilds one completion as it was recorded. Entries from before ids existed
     * are tied to the live exercise with the same name and added date, skipping
     * {@code usedIds} so duplicate names map to distinct exercises. Null if unreadable.
     */
    public static ExerciseData decode(String entry, Collection<ExerciseData> live, Set<String> usedIds) {
        try {
            String[] p = entry.split("\\|");
            LocalDate added = LocalDate.parse(p[1]);
            ExerciseData match = null;
            if (p.length < 6)
                for (ExerciseData x : live)
                    if (x.getName().equals(p[0]) && added.equals(x.getAddedDate())
                            && !usedIds.contains(x.getId())) { match = x; break; }
            ExerciseData out;
            if (p.length >= 5) {
                out = new ExerciseData(p[0], p[2], p[3], Integer.parseInt(p[4]), added);
                out.setId(p.length >= 6 ? p[5] : match != null ? match.getId() : null);
            } else if (match != null) out = match.snapshot();
            else return null;
            usedIds.add(out.getId());
            return out;
        } catch (Exception e) {
            return null; // one bad entry must not take the rest of the day with it
        }
    }

    // ── Logged sets ──────────────────────────────────────────────────────────

    /** One exercise's sets on one day, in the order they were logged. */
    public static List<SetLog> setsFor(List<SetLog> logs, ExerciseData ex, LocalDate date) {
        List<SetLog> out = new ArrayList<>();
        for (SetLog s : logs) if (s.getDate().equals(date) && s.belongsTo(ex)) out.add(s);
        return out;
    }

    /** Removes a set and closes the gap in that day's numbering. */
    public static void deleteSet(List<SetLog> logs, ExerciseData ex, SetLog set) {
        logs.remove(set);
        int n = 1;
        for (SetLog s : setsFor(logs, ex, set.getDate()))
            logs.set(logs.indexOf(s), s.withNumber(n++));
    }

    /** Heaviest logged weight for a lift, by name like the PR list. 0 if none. */
    public static double bestWeightKg(List<SetLog> logs, String lift) {
        double best = 0;
        for (SetLog s : logs)
            if (!s.isBodyweight() && s.getExerciseName().equalsIgnoreCase(lift))
                best = Math.max(best, s.getWeightKg());
        return best;
    }
}

package com.ironpulse.data;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Names a weekly split and says how often it trains each major muscle group.
 * Input is one set of {@link AppRepository#classifyExercise} groups per training
 * day. Pure, so it's unit-testable on the JVM.
 */
public final class SplitCheck {
    public static final String PPL = "Push/Pull/Legs", UPPER_LOWER = "Upper/Lower",
            FULL_BODY = "Full Body", BRO = "Bro Split", CUSTOM = "Custom", NONE = "None";
    private static final String[] MAJOR = {"Push", "Pull", "Legs"};

    private SplitCheck() {}

    public static String detect(Collection<Set<String>> days) {
        if (days.isEmpty()) return NONE;
        int full = 0, push = 0, pull = 0, upper = 0, lower = 0;
        for (Set<String> d : days) {
            boolean hasPush = d.contains("Push"), hasPull = d.contains("Pull"), hasLegs = d.contains("Legs");
            if (hasPush && hasPull && hasLegs) full++;
            if (hasPush && !hasPull) push++;
            if (hasPull && !hasPush) pull++;
            if (hasLegs) lower++;
            else if (hasPush || hasPull || d.contains("Arms")) upper++;
        }
        if (full > 0 && full >= days.size() - 1) return FULL_BODY;
        if (push > 0 && pull > 0 && lower > 0 && days.size() >= 3) return PPL;
        if (upper > 0 && lower > 0) return UPPER_LOWER;
        // "Bro split" means once a week each — not simply "few training days"
        int most = 0;
        for (String g : MAJOR) most = Math.max(most, timesAWeek(days, g));
        return days.size() >= 2 && most == 1 ? BRO : CUSTOM;
    }

    public static int timesAWeek(Collection<Set<String>> days, String group) {
        int n = 0;
        for (Set<String> d : days) if (d.contains(group)) n++;
        return n;
    }

    /** What a custom split actually covers, and the one or two things to change. */
    public static List<String> customAdvice(Collection<Set<String>> days) {
        List<String> trained = new ArrayList<>(), missing = new ArrayList<>(), once = new ArrayList<>();
        for (String g : MAJOR) {
            int n = timesAWeek(days, g);
            String name = g.toLowerCase(Locale.ROOT);
            if (n == 0) missing.add(g.equals("Legs") ? "leg" : name); else trained.add(name + " " + n + "×");
            if (n == 1) once.add(name);
        }
        List<String> out = new ArrayList<>();
        if (!trained.isEmpty()) out.add("Each week you train " + join(trained) + ".");
        if (!missing.isEmpty()) out.add("Add " + join(missing) + " work to cover every major muscle group.");
        if (!once.isEmpty()) out.add("Aim for twice a week on " + join(once) + " for more growth.");
        if (missing.isEmpty() && once.isEmpty()) out.add("That's at least twice each — a great frequency for growth.");
        return out;
    }

    private static String join(List<String> l) {
        if (l.size() == 1) return l.get(0);
        return String.join(", ", l.subList(0, l.size() - 1)) + " and " + l.get(l.size() - 1);
    }
}

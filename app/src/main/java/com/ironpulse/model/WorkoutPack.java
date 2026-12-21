package com.ironpulse.model;

import java.util.List;

/** A file of workout templates shared between phones. Separate from mods. */
public class WorkoutPack {
    /** Always "workouts", so other JSON files aren't mistaken for one. */
    public String type;
    public int format;
    public List<Workout> workouts;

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

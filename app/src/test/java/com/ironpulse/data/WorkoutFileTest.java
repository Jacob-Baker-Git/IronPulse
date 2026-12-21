package com.ironpulse.data;

import static org.junit.Assert.*;

import com.ironpulse.model.ExerciseData;
import java.util.*;
import org.junit.Test;

public class WorkoutFileTest {
    private static String file(String exercise) {
        return "{\"type\":\"workouts\",\"format\":1,\"workouts\":[{\"name\":\"W\",\"exercises\":[{" + exercise + "}]}]}";
    }

    private static void refused(String json) {
        try { WorkoutFile.parse(json); }
        catch (WorkoutFile.BadFile e) { assertFalse(e.getMessage().isEmpty()); return; }
        fail("Accepted: " + json);
    }

    @Test public void templatesSurviveSharing() throws Exception {
        List<List<String>> saved = Arrays.asList(
                Arrays.asList("Push", "Bench Press|62.5|4x6|180", "Dips||3x10|90"), Arrays.asList("Legs", "Squat|80|5x5|240"));
        List<List<String>> back = WorkoutFile.parse(WorkoutFile.toJson(saved));
        assertEquals(2, back.size());
        String[] bench = back.get(0).get(1).split("\\|"), dips = back.get(0).get(2).split("\\|");
        assertEquals(62.5, new ExerciseData(bench[0], bench[1], bench[2], 0).getWeightKg(), 0);
        assertEquals("180", bench[3]);
        assertTrue(new ExerciseData(dips[0], dips[1], dips[2], 0).isBodyweight());
        assertEquals(back, WorkoutFile.parse(WorkoutFile.toJson(back))); // so adding the same file twice is spotted
    }

    @Test public void refusesBadFiles() {
        for (String s : new String[]{"", "null", "[]", "{}", "hello", "{\"format\":1,\"id\":\"a-mod\"}"}) refused(s);
        refused(file("\"name\":\"Squat\",\"sets\":0,\"reps\":5,\"restSeconds\":60"));
        refused(file("\"name\":\"Squat\",\"sets\":3,\"reps\":5,\"restSeconds\":60,\"weightKg\":1e9"));
        refused(file("\"name\":\"Squat\",\"sets\":3,\"reps\":5,\"restSeconds\":60,\"weightKg\":NaN"));
        refused(file("\"sets\":3,\"reps\":5,\"restSeconds\":60"));
    }
}

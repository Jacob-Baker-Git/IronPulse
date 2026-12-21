package com.ironpulse.data;

import static org.junit.Assert.*;

import com.ironpulse.model.ExerciseData;
import com.ironpulse.model.RecordData;
import com.ironpulse.model.SetLog;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;
import org.junit.Test;

public class TrainingLogTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 10, 5);

    private static ExerciseData ex(String name, String weight) {
        return new ExerciseData(name, weight, "3x10", 90, MONDAY);
    }

    private static SetLog set(ExerciseData ex, int n, double kg) {
        return new SetLog(MONDAY, ex.getId(), ex.getName(), n, kg, 10, false);
    }

    // ── Changing the plan must not rewrite the past ──────────────────────────

    @Test public void addedWeekdayOnlyCountsFromTheEdit() {
        ExerciseData bench = ex("Bench", "60");
        LocalDate edit = MONDAY.plusWeeks(3);
        bench.setDays(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), edit);
        assertFalse("past Thursday is not a missed day", bench.isScheduledOn(MONDAY.plusDays(3)));
        assertTrue(bench.isScheduledOn(edit.plusDays(3)));
        assertTrue("Mondays are unaffected", bench.isScheduledOn(MONDAY));
        assertFalse(bench.isScheduledOn(MONDAY.minusWeeks(1)));
    }

    @Test public void laterEditKeepsEarlierStartDates() {
        ExerciseData bench = ex("Bench", "60");
        bench.setDays(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), MONDAY.plusWeeks(3));
        bench.setDays(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY), MONDAY.plusWeeks(5));
        assertFalse(bench.isScheduledOn(MONDAY.plusDays(3)));
        assertTrue(bench.isScheduledOn(MONDAY.plusWeeks(3).plusDays(3)));
        assertFalse(bench.isScheduledOn(MONDAY.plusWeeks(3).plusDays(4)));
    }

    @Test public void trainedDayStaysCompleteAfterItsExercisesAreDeleted() {
        List<ExerciseData> done = List.of(ex("Bench", "60").snapshot());
        assertTrue(TrainingLog.isComplete(List.of(), done, true));
        assertFalse("today needs a plan", TrainingLog.isComplete(List.of(), done, false));
        assertFalse(TrainingLog.isComplete(List.of(), List.of(), true));
    }

    @Test public void snapshotKeepsThatDaysNumbersButIsTheSameExercise() {
        ExerciseData bench = ex("Bench", "60");
        ExerciseData done = bench.snapshot();
        bench.setWeight("80");
        assertEquals(60, done.getWeightKg(), 0);
        assertTrue(TrainingLog.isComplete(List.of(bench), List.of(done), true));
    }

    // ── completed.json ───────────────────────────────────────────────────────

    @Test public void completionRoundTripsWithoutPickingUpLaterEdits() {
        ExerciseData bench = ex("Bench", "62.5");
        String entry = TrainingLog.encode(bench.snapshot());
        bench.setWeight("80");
        ExerciseData back = TrainingLog.decode(entry, List.of(bench), new HashSet<>());
        assertEquals(bench, back);
        assertEquals(62.5, back.getWeightKg(), 0);
        assertEquals("3x10", back.getReps());
    }

    @Test public void bodyweightRoundTrips() {
        ExerciseData back = TrainingLog.decode(TrainingLog.encode(ex("Dip", "BW")), List.of(), new HashSet<>());
        assertTrue(back.isBodyweight());
    }

    @Test public void legacyEntriesWithDuplicateNamesMapToDistinctExercises() {
        ExerciseData a = ex("Bench", "60"), b = ex("Bench", "60");
        Set<String> used = new HashSet<>();
        assertEquals(a, TrainingLog.decode("Bench|" + MONDAY, List.of(a, b), used));
        assertEquals(b, TrainingLog.decode("Bench|" + MONDAY + "|60|3x10|90", List.of(a, b), used));
    }

    @Test public void unreadableEntryIsSkippedNotThrown() {
        assertNull(TrainingLog.decode("Bench|not-a-date|60|3x10|90|id", List.of(), new HashSet<>()));
        assertNull(TrainingLog.decode("Bench", List.of(), new HashSet<>()));
    }

    // ── Correcting sets ──────────────────────────────────────────────────────

    @Test public void deletingASetRenumbersOnlyThatExercise() {
        ExerciseData bench = ex("Bench", "60"), row = ex("Row", "50");
        List<SetLog> logs = new ArrayList<>(List.of(
                set(bench, 1, 60), set(row, 1, 50), set(bench, 2, 600), set(bench, 3, 62)));
        TrainingLog.deleteSet(logs, bench, logs.get(2));
        List<SetLog> left = TrainingLog.setsFor(logs, bench, MONDAY);
        assertEquals(2, left.size());
        assertEquals(2, left.get(1).getSetNumber());
        assertEquals(62, left.get(1).getWeightKg(), 0);
        assertEquals(1, TrainingLog.setsFor(logs, row, MONDAY).get(0).getSetNumber());
    }

    @Test public void mistypedPrFallsBackToBestRemainingSet() {
        RecordData r = new RecordData("Bench", "60");
        assertTrue(r.raiseTo(62));
        assertTrue(r.raiseTo(650));
        r.recompute(62);
        assertEquals("62", r.getWeight());
        r.recompute(0);
        assertEquals("back to the value before auto-tracking", "60", r.getWeight());
    }

    @Test public void handEnteredPrIsNeverLoweredByLogs() {
        RecordData r = new RecordData("Bench", "100");
        assertFalse(r.raiseTo(60));
        r.recompute(60);
        assertEquals("100", r.getWeight());
        r.raiseTo(105);
        r.setWeight("110");
        r.recompute(60);
        assertEquals("110", r.getWeight());
    }
}

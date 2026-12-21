package com.ironpulse.data;

import static org.junit.Assert.*;

import com.ironpulse.model.ExerciseData;
import com.ironpulse.model.Food;
import com.ironpulse.model.Mod;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.junit.Test;

public class ModFileTest {
    private static String mod(String id, String sections) {
        return "{\"format\":1,\"id\":\"" + id + "\",\"name\":\"" + id + "\"," + sections + "}";
    }
    private static final String THEME = "\"theme\":{\"accent\":\"#FF7A59\"}";

    private static void refused(String json) {
        try { ModFile.parse(json); }
        catch (ModFile.BadMod e) { assertFalse(e.getMessage().isEmpty()); return; }
        fail("Accepted: " + json);
    }

    private static String exercise(String fields) {
        return mod("ab", "\"workouts\":[{\"name\":\"W\",\"exercises\":[{" + fields + "}]}]");
    }

    @Test public void examplesInTheRepoLoad() throws Exception {
        File dir = new File("../mods");
        File[] files = dir.listFiles((d, n) -> n.endsWith(".json"));
        assertNotNull(dir.getAbsolutePath(), files);
        assertTrue(files.length >= 2);
        for (File f : files) {
            Mod m = ModFile.parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            assertEquals(f.getName(), m.id + ".json");
        }
    }

    @Test public void refusesThingsThatArentMods() {
        for (String s : new String[]{"", "null", "hello", "[]", "{}", "{\"format\":1", "{\"format\":\"x\"}"}) refused(s);
        refused(mod("ab", THEME).replace("\"format\":1", "\"format\":2")); // from a newer app
        refused(mod("../etc", THEME)); // the id becomes a file name
        refused(mod("ab", "\"foods\":[]")); // changes nothing
    }

    @Test public void refusesBadContent() {
        refused(mod("ab", "\"foods\":[null]"));
        refused(mod("ab", "\"foods\":[{\"cals\":1}]"));
        refused(mod("ab", "\"foods\":[{\"name\":\"x\",\"cals\":NaN}]"));
        refused(mod("ab", "\"foods\":[{\"name\":\"x\",\"cals\":-5}]"));
        refused(mod("ab", "\"workouts\":[{\"name\":\"W\"}]"));
        refused(mod("ab", "\"labels\":{\"today\":null}"));
        refused(mod("ab", "\"labels\":{\"today\":\"A name far too long for a tab\"}"));
        refused(exercise("\"name\":\"Squat\",\"sets\":0,\"reps\":5,\"restSeconds\":60"));
        refused(exercise("\"name\":\"Squat\",\"sets\":3,\"reps\":5,\"restSeconds\":60,\"weightKg\":1e9"));
    }

    @Test public void refusesUnreadableThemes() {
        refused(mod("ab", "\"theme\":{\"accent\":\"red\"}"));
        refused(mod("ab", "\"theme\":{\"dark\":{\"text\":\"#0A0C10\"}}"));
        refused(mod("ab", "\"theme\":{\"light\":{\"background\":\"#222222\"}}")); // against the default text
        refused(mod("ab", "\"theme\":{\"accent\":\"#151A22\"}"));
    }

    @Test public void defaultColoursPassTheirOwnCheck() throws Exception {
        Mod m = ModFile.parse(mod("ab", "\"theme\":{}"));
        assertEquals(0xFF3EE08F, ModFile.accent(m.theme));
        assertEquals(0xFF0A0C10, ModFile.colours(m.theme, true)[0]);
        assertEquals(0xFFF4F5F7, ModFile.colours(m.theme, false)[0]);
    }

    @Test public void newestSwitchedOnModWins() throws Exception {
        List<Mod> mods = new ArrayList<>();
        Mod a = ModFile.parse(mod("aa", THEME + ",\"labels\":{\"today\":\"A\"}"));
        Mod b = ModFile.parse(mod("bb", THEME + ",\"labels\":{\"today\":\"B\"}"));
        assertEquals("Today", ModFile.label(mods, "today", "Today"));
        ModFile.install(mods, a);
        ModFile.install(mods, b);
        assertSame(b, ModFile.themeMod(mods));
        assertEquals("B", ModFile.label(mods, "today", "Today"));
        ModFile.setEnabled(mods, b, false);
        assertSame(a, ModFile.themeMod(mods));
        ModFile.setEnabled(mods, b, true);
        ModFile.setEnabled(mods, a, true);
        assertSame(a, ModFile.themeMod(mods));
        ModFile.install(mods, ModFile.parse(mod("aa", THEME))); // update, not a second copy
        assertEquals(2, mods.size());
    }

    @Test public void workoutsBecomeTemplatesOnlyWhileOn() throws Exception {
        List<Mod> mods = new ArrayList<>();
        Mod m = ModFile.parse(exercise("\"name\":\"Row|DB\",\"weightKg\":22.5,\"sets\":3,\"reps\":8,\"restSeconds\":60"));
        ModFile.install(mods, m);
        assertEquals(Arrays.asList("W", "Row/DB|22.5|3x8|60"), ModFile.templates(mods).get(0));
        ModFile.setEnabled(mods, m, false);
        assertTrue(ModFile.templates(mods).isEmpty());
    }

    @Test public void savedWorkoutsSurviveSharing() throws Exception {
        List<List<String>> saved = Arrays.asList(Arrays.asList("Push", "Bench Press|62.5|4x6|180", "Dips||3x10|90"));
        Mod shared = ModFile.fromSaved("My Push!", "Sam", saved, Arrays.asList(new Food("Oats", 150, 5, 27, 3)));
        shared.enabled = true;
        String json = ModFile.toJson(shared);
        assertFalse(json.contains("enabled"));
        Mod back = ModFile.parse(json);
        assertEquals("my-push-sam", back.id);
        assertEquals("2 things", "1 workout, 1 food", ModFile.contents(back));
        ModFile.install(new ArrayList<>(), back);
        List<String> t = ModFile.templates(Collections.singletonList(back)).get(0);
        String[] p = t.get(1).split("\\|"), dips = t.get(2).split("\\|");
        assertEquals(62.5, new ExerciseData(p[0], p[1], p[2], 0).getWeightKg(), 0);
        assertTrue(new ExerciseData(dips[0], dips[1], dips[2], 0).isBodyweight());
        assertEquals("Oats", ModFile.foods(Collections.singletonList(back)).get(0).getName());
    }

    @Test public void sharingNeedsAName() {
        try { ModFile.fromSaved("  ", "", new ArrayList<>(), Arrays.asList(new Food("Oats", 1, 1, 1, 1))); fail(); }
        catch (ModFile.BadMod expected) {}
    }
}

package com.ironpulse.data;

import static org.junit.Assert.*;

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

    private static List<Mod> on(String... sections) throws Exception {
        List<Mod> mods = new ArrayList<>();
        for (int i = 0; i < sections.length; i++) ModFile.install(mods, ModFile.parse(mod("mod" + i, sections[i])));
        return mods;
    }

    @Test public void examplesInTheRepoLoad() throws Exception {
        File dir = new File("../mods");
        File[] files = dir.listFiles((d, n) -> n.endsWith(".json"));
        assertNotNull(dir.getAbsolutePath(), files);
        assertTrue(files.length >= 4);
        for (File f : files) {
            Mod m = ModFile.parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            assertEquals(f.getName(), m.id + ".json");
        }
    }

    @Test public void theGuideListsEveryOption() throws Exception {
        String guide = new String(Files.readAllBytes(new File("../docs/MODS.md").toPath()), StandardCharsets.UTF_8);
        Set<String> words = new TreeSet<>(ModFile.FEATURES);
        for (Map.Entry<String, List<String>> e : ModFile.STYLES.entrySet()) { words.add(e.getKey()); words.addAll(e.getValue()); }
        for (Map.Entry<String, List<String>> e : ModFile.PAGES.entrySet()) { words.add(e.getKey()); words.addAll(e.getValue()); }
        for (String w : words) assertTrue("docs/MODS.md is missing " + w, guide.contains("`" + w + "`"));
    }

    @Test public void refusesThingsThatArentMods() {
        for (String s : new String[]{"", "null", "hello", "[]", "{}", "{\"format\":1", "{\"format\":\"x\"}"}) refused(s);
        refused(mod("ab", THEME).replace("\"format\":1", "\"format\":2")); // from a newer app
        refused(mod("../etc", THEME)); // the id becomes a file name
        refused(mod("ab", "\"style\":{}")); // changes nothing
    }

    @Test public void refusesUnknownOrBrokenChoices() {
        refused(mod("ab", "\"style\":{\"font\":\"wingdings\"}"));
        refused(mod("ab", "\"style\":{\"font\":null}"));
        refused(mod("ab", "\"style\":{\"gravity\":\"off\"}"));
        refused(mod("ab", "\"tabs\":[]"));
        refused(mod("ab", "\"tabs\":[\"today\",\"today\"]"));
        refused(mod("ab", "\"tabs\":[\"settings\"]"));
        refused(mod("ab", "\"tabs\":[null]"));
        refused(mod("ab", "\"labels\":{\"today\":null}"));
        refused(mod("ab", "\"labels\":{\"today\":\"A name far too long for a tab\"}"));
        refused(mod("ab", "\"icons\":{\"today\":\"not an icon\"}"));
        refused(mod("ab", "\"pages\":{\"today\":null}"));
        refused(mod("ab", "\"pages\":{\"today\":[\"rings\"]}")); // belongs to another page
        refused(mod("ab", "\"pages\":{\"nowhere\":[\"week\"]}"));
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

    @Test public void withoutModsNothingChanges() {
        List<Mod> none = Collections.emptyList();
        assertNull(ModFile.themeMod(none));
        assertNull(ModFile.tabsMod(none));
        assertNull(ModFile.icon(none, "today"));
        assertEquals("Today", ModFile.label(none, "today", "Today"));
        assertEquals("default", ModFile.style(none, "font"));
        for (String page : ModFile.PAGES.keySet()) assertEquals(ModFile.PAGES.get(page), ModFile.sections(none, page));
    }

    @Test public void modsCombineAndTheNewestSwitchedOnWins() throws Exception {
        List<Mod> mods = on("\"style\":{\"font\":\"mono\",\"corners\":\"round\"},\"labels\":{\"today\":\"A\"}",
                "\"style\":{\"font\":\"serif\"},\"labels\":{\"today\":\"B\"}");
        Mod first = mods.get(0), second = mods.get(1);
        assertEquals("serif", ModFile.style(mods, "font"));
        assertEquals("round", ModFile.style(mods, "corners")); // only the first sets it
        assertEquals("B", ModFile.label(mods, "today", "Today"));
        ModFile.setEnabled(mods, second, false);
        assertEquals("mono", ModFile.style(mods, "font"));
        ModFile.setEnabled(mods, second, true);
        ModFile.setEnabled(mods, first, true);
        assertEquals("mono", ModFile.style(mods, "font"));
        ModFile.install(mods, ModFile.parse(mod("mod0", THEME))); // an update, not a second copy
        assertEquals(2, mods.size());
        assertEquals("serif", ModFile.style(mods, "font"));
    }

    @Test public void sectionsYouNeedCantBeHidden() throws Exception {
        List<Mod> mods = on("\"pages\":{\"today\":[\"week\"],\"food\":[\"log\",\"rings\"],\"progress\":[\"calendar\"]}");
        assertEquals(Arrays.asList("week", "exercises"), ModFile.sections(mods, "today"));
        assertEquals(Arrays.asList("log", "rings", "quickadd"), ModFile.sections(mods, "food"));
        assertEquals(Collections.singletonList("calendar"), ModFile.sections(mods, "progress"));
    }

    @Test public void sharedFileLeavesOutTheSwitch() throws Exception {
        Mod m = on(THEME).get(0);
        assertTrue(m.enabled);
        assertFalse(ModFile.toJson(m).contains("enabled"));
        assertEquals("mod0", ModFile.parse(ModFile.toJson(m)).id);
    }
}

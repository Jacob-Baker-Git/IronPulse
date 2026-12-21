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
        File[] files = dir.listFiles((d, n) -> n.matches(".*\\.(json|html)"));
        assertNotNull(dir.getAbsolutePath(), files);
        assertTrue(files.length >= 6);
        for (File f : files) {
            Mod m = ModFile.parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            assertEquals(f.getName(), m.id + (m.screens == null ? ".json" : ".html"));
        }
    }

    @Test public void theGuideListsEveryOption() throws Exception {
        String guide = new String(Files.readAllBytes(new File("../docs/MODS.md").toPath()), StandardCharsets.UTF_8);
        Set<String> words = new TreeSet<>(ModFile.FEATURES);
        for (Map.Entry<String, List<String>> e : ModFile.STYLES.entrySet()) { words.add(e.getKey()); words.addAll(e.getValue()); }
        for (Map.Entry<String, List<String>> e : ModFile.PAGES.entrySet()) { words.add(e.getKey()); words.addAll(e.getValue()); }
        for (String w : words) assertTrue("docs/MODS.md is missing " + w, guide.contains("`" + w + "`"));
    }

    private static String page(String settings) {
        return "<!doctype html>\n<script type='application/json' id='mod'>" + settings + "</script><p>Hi \u2028 \ud83d\udcaa</p>";
    }

    @Test public void aWebPageWithSettingsIsAScreenMod() throws Exception {
        String html = page(mod("my-screen", THEME));
        Mod m = ModFile.parse(html);
        assertEquals(html, m.screens.get("today"));
        assertNotNull(m.theme);
        assertEquals(html, ModFile.parse(ModFile.toJson(m)).screens.get("today")); // shared as .json
        assertEquals(html, ModFile.parse("\uFEFF" + html).screens.get("today").substring(1)); // saved by Notepad
        ModFile.parse(page("{\"format\":1,\"id\":\"ab\",\"name\":\"A\"}")); // a screen alone is enough
        refused("<p>Just a page</p>");
        refused(page("null"));
        refused(page("{oops"));
        refused(page(mod("../etc", THEME)));
        refused(mod("ab", "\"screens\":{\"settings\":\"<p>\"}")); // the way to turn mods off stays ours
        refused(mod("ab", "\"screens\":{\"today\":\" \"}"));
        refused(mod("ab", "\"screens\":{\"today\":null}"));
    }

    @Test public void theNewestScreenShowsUntilSwitchedOff() throws Exception {
        List<Mod> mods = on("\"screens\":{\"today\":\"<p>A\"}", "\"screens\":{\"today\":\"<p>B\"}", THEME);
        assertEquals("mod1", ModFile.screenMod(mods, "today").id);
        ModFile.setEnabled(mods, mods.get(1), false);
        assertEquals("mod0", ModFile.screenMod(mods, "today").id);
        for (Mod m : mods) m.enabled = false;
        assertNull(ModFile.screenMod(mods, "today"));
        assertFalse(ModFile.anyOn(mods));
    }

    @Test public void theGuideListsEverythingAScreenCanUse() throws Exception {
        String guide = new String(Files.readAllBytes(new File("../docs/MODS.md").toPath()), StandardCharsets.UTF_8);
        String shell = new String(Files.readAllBytes(new File("src/main/assets/screen.html").toPath()), StandardCharsets.UTF_8);
        java.util.regex.Matcher f = java.util.regex.Pattern.compile("(?m)^    (\\w+)\\(.*\\) \\{").matcher(shell);
        int found = 0;
        for (; f.find(); found++) assertTrue("docs/MODS.md is missing " + f.group(1), guide.contains("app." + f.group(1) + "("));
        assertEquals(8, found);
        assertTrue(shell.contains("/*THEME*/") && shell.contains("<!--MOD-->") && shell.contains("default-src 'none'"));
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

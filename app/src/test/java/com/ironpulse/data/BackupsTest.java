package com.ironpulse.data;

import static org.junit.Assert.*;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class BackupsTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private File data, backups, stage;

    @Before public void setUp() throws Exception {
        data = tmp.newFolder("data"); stage = tmp.newFolder("stage");
        backups = new File(data, "backups");
    }

    private void put(String name, String text) throws Exception { Files.write(new File(data, name).toPath(), text.getBytes()); }

    @Test public void aBackupComesBackTheSame() throws Exception {
        put("exercises.json", "[]");
        put("prefs.json", "{\"darkMode\":true}");
        put("private.txt", "not ours");
        File zip = new File(tmp.getRoot(), "b.zip");
        assertEquals(2, Backups.write(data, zip));
        assertEquals(new HashSet<>(Arrays.asList("exercises.json", "prefs.json")), Backups.unpack(new FileInputStream(zip), stage));
        assertEquals("{\"darkMode\":true}", new String(Files.readAllBytes(new File(stage, "prefs.json").toPath())));
    }

    @Test public void brokenOrStrangeBackupsAreRefused() throws Exception {
        File zip = new File(tmp.getRoot(), "b.zip");
        put("exercises.json", "[{oops");
        Backups.write(data, zip);
        try { Backups.unpack(new FileInputStream(zip), stage); fail(); } catch (Exception expected) {}
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("../prefs.json"));
            out.write("{}".getBytes());
        }
        assertTrue(Backups.unpack(new FileInputStream(zip), stage).isEmpty());
        assertFalse(new File(tmp.getRoot(), "prefs.json").exists());
    }

    @Test public void automaticBackupsKeepTheNewestOfEachKind() throws Exception {
        Backups.auto(data, backups, Backups.DAILY, "2026-01-01");
        assertTrue(Backups.list(backups).isEmpty()); // nothing to save yet
        put("prefs.json", "{}");
        for (int d = 10; d < 20; d++) Backups.auto(data, backups, Backups.DAILY, "2026-01-" + d);
        for (int d = 10; d < 15; d++) Backups.auto(data, backups, Backups.BEFORE_MOD, "2026-01-" + d + "T09-30");
        List<File> kept = Backups.list(backups);
        assertEquals(10, kept.size());
        assertEquals("day-2026-01-19.zip", kept.get(0).getName());
        int beforeMod = 0;
        for (File f : kept) if (f.getName().startsWith(Backups.BEFORE_MOD)) beforeMod++;
        assertEquals(3, beforeMod);
        assertFalse(new File(backups, "mod-2026-01-11T09-30.zip").exists());
    }

    @Test public void theFirstBackupOfTheDayStays() throws Exception {
        put("prefs.json", "{}");
        Backups.auto(data, backups, Backups.DAILY, "2026-01-01");
        put("prefs.json", "{\"darkMode\":false}");
        Backups.auto(data, backups, Backups.DAILY, "2026-01-01");
        Backups.unpack(new FileInputStream(Backups.list(backups).get(0)), stage);
        assertEquals("{}", new String(Files.readAllBytes(new File(stage, "prefs.json").toPath())));
    }
}

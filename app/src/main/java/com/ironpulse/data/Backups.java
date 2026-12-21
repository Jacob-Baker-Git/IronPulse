package com.ironpulse.data;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Backup zips: writing, checking, and the automatic ones kept on the phone. No Android imports. */
public final class Backups {
    /** File name starts of the automatic backups, and how many of each to keep. */
    public static final String DAILY = "day-", BEFORE_MOD = "mod-";
    private static final int KEEP_DAILY = 7, KEEP_BEFORE_MOD = 3;

    private Backups() {}

    /** Zips the data files in {@code dataDir}. Returns how many there were; with none, no zip is left. */
    public static int write(File dataDir, File zip) throws IOException {
        int added = 0;
        File tmp = new File(zip.getPath() + ".tmp"); // a half-written zip must not look like a backup
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(tmp))) {
            for (String name : AppRepository.DATA_FILES) {
                File f = new File(dataDir, name);
                if (!f.exists()) continue;
                out.putNextEntry(new ZipEntry(name));
                try (InputStream in = new FileInputStream(f)) { copy(in, out); }
                out.closeEntry();
                added++;
            }
        } catch (IOException e) { tmp.delete(); throw e; }
        if (added == 0) tmp.delete();
        else if (!tmp.renameTo(zip)) { tmp.delete(); throw new IOException("Couldn't save " + zip.getName()); }
        return added;
    }

    /**
     * Unpacks a backup into {@code stage} and checks that every file would load.
     * Returns the names found; throws if any is broken.
     */
    public static Set<String> unpack(InputStream backup, File stage) throws IOException {
        Set<String> known = new HashSet<>(Arrays.asList(AppRepository.DATA_FILES)), found = new HashSet<>();
        try (ZipInputStream in = new ZipInputStream(backup)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (!known.contains(e.getName())) continue; // also guards against zip-slip paths
                File staged = new File(stage, e.getName());
                try (OutputStream out = new FileOutputStream(staged)) { copy(in, out); }
                try (Reader r = new FileReader(staged)) { AppRepository.validate(e.getName(), r); }
                found.add(e.getName());
            }
        }
        return found;
    }

    /** Saves an automatic backup unless it exists already, and drops the oldest of its kind. */
    public static void auto(File dataDir, File backupDir, String kind, String when) throws IOException {
        backupDir.mkdirs();
        File zip = new File(backupDir, kind + when + ".zip");
        if (!zip.exists()) write(dataDir, zip);
        List<File> old = list(backupDir);
        old.removeIf(f -> !f.getName().startsWith(kind));
        for (File f : old.subList(Math.min(old.size(), kind.equals(DAILY) ? KEEP_DAILY : KEEP_BEFORE_MOD), old.size())) f.delete();
    }

    /** The automatic backups, newest first. */
    public static List<File> list(File backupDir) {
        File[] files = backupDir.listFiles((d, n) -> n.matches("(day|mod)-.*\\.zip"));
        List<File> out = new ArrayList<>(files == null ? Collections.emptyList() : Arrays.asList(files));
        out.sort(Comparator.comparing((File f) -> f.getName().substring(4)).reversed()); // ISO dates sort as text
        return out;
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
    }
}

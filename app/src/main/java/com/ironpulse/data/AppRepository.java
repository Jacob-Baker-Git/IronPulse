package com.ironpulse.data;
import android.content.Context;
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import com.ironpulse.model.*;
import java.io.*;
import java.lang.reflect.Type;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

public class AppRepository {
    /** Every JSON file the app persists — used by save, clear, and backup. */
    public static final String[] DATA_FILES = {
            "exercises.json","body.json","records.json","cardio.json","setlogs.json",
            "rest_days.json","custom_splits.json","completed.json","foods.json",
            "foodlog.json","prefs.json","achievements.json","mods.json"};

    private static Type typeOf(String file) {
        switch (file) {
            case "exercises.json": return new TypeToken<List<ExerciseData>>(){}.getType();
            case "body.json": return new TypeToken<List<BodyWeightEntry>>(){}.getType();
            case "achievements.json": return new TypeToken<Map<String,String>>(){}.getType();
            case "records.json": return new TypeToken<List<RecordData>>(){}.getType();
            case "cardio.json": return new TypeToken<List<CardioEntry>>(){}.getType();
            case "setlogs.json": return new TypeToken<List<SetLog>>(){}.getType();
            case "rest_days.json": return new TypeToken<List<String>>(){}.getType();
            case "custom_splits.json": return new TypeToken<List<List<String>>>(){}.getType();
            case "completed.json": return new TypeToken<Map<String,List<String>>>(){}.getType();
            case "foods.json": return new TypeToken<List<Food>>(){}.getType();
            case "foodlog.json": return new TypeToken<Map<String,List<Food>>>(){}.getType();
            case "prefs.json": return new TypeToken<Map<String,Object>>(){}.getType();
            case "mods.json": return new TypeToken<List<Mod>>(){}.getType();
            default: throw new IllegalArgumentException(file);
        }
    }

    private static Gson newGson() {
        return new GsonBuilder()
                .registerTypeAdapter(LocalDate.class, new LocalDateAdapter())
                .registerTypeAdapter(DayOfWeek.class, new DayOfWeekAdapter())
                .create(); // compact: every change rewrites these files
    }

    /** Parses a backup file exactly as {@link #load} would; throws if it couldn't be loaded. */
    public static void validate(String file, Reader r) {
        if (newGson().fromJson(r, typeOf(file)) == null) throw new JsonSyntaxException(file + " is empty");
    }

    private static AppRepository instance;
    private final Context context;
    private final Gson gson;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    public final List<ExerciseData> exercises = new ArrayList<>();
    public final Map<LocalDate, List<ExerciseData>> completed = new HashMap<>();
    public final List<BodyWeightEntry> bodyEntries = new ArrayList<>();
    /** Unlocked achievements: id → ISO date unlocked. */
    public final Map<String,String> achievements = new HashMap<>();
    public final List<RecordData> records = new ArrayList<>();
    public final List<CardioEntry> cardio = new ArrayList<>();
    public final List<SetLog> setLogs = new ArrayList<>();
    public final Set<java.time.DayOfWeek> restDays = new HashSet<>();
    /** Custom split templates. Each entry: [0]=name, [1..n]="exercise|weight|setsxreps|rest" */
    public final List<List<String>> customSplits = new ArrayList<>();
    public final String[] macroGoals  = {"","","",""};
    public final String[] macroActual = {"","","",""};
    /** Quick-add food log, keyed by day. Each entry is a macro snapshot. */
    public final Map<LocalDate, List<Food>> foodLog = new HashMap<>();
    /** User-saved foods/meals shown as quick-add chips. */
    public final List<Food> savedFoods = new ArrayList<>();
    /** Installed mods, on or off. Where two clash, the later one wins (see {@link ModFile}). */
    public final List<Mod> mods = new ArrayList<>();
    public double heightCm = 0;
    /** Body-weight goal tracking. startWeightKg is the anchor entered in the macro calculator. */
    public double startWeightKg = 0;
    public double goalWeightKg = 0;
    public boolean darkMode = true;
    /** "Male" / "Female" — asked once on first launch, changeable in Settings. */
    public String gender = "";
    /** Show weights in pounds instead of kilograms (kg is always stored). */
    public boolean useLbs = false;
    /** Daily workout reminder (fires only on days with unfinished exercises). */
    public boolean reminderEnabled = false;
    public int reminderHour = 18;
    public int reminderMinute = 0;
    /** Feature ids pinned to the bottom bar, in order. Any length, even empty (••• is always added). */
    public final List<String> navBar = new ArrayList<>(Arrays.asList("today", "progress", "food"));

    /** The user's own bar while a mod has set {@link #navBar}, to go back to afterwards. */
    private final List<String> ownNavBar = new ArrayList<>();
    /** Which mod's bar is in place ("" = none), so later edits by the user aren't undone. */
    private String navBarMod = "";

    /** Call after mods change: puts a mod's bar in place, or the user's own back. */
    public void applyModTabs() {
        Mod m = ModFile.tabsMod(mods);
        String now = m == null ? "" : m.id + m.tabs;
        if (now.equals(navBarMod)) return;
        if (navBarMod.isEmpty()) { ownNavBar.clear(); ownNavBar.addAll(navBar); }
        navBar.clear();
        navBar.addAll(m == null ? ownNavBar : m.tabs);
        navBarMod = now;
    }

    /** The way out when a mod makes the app hard to use. */
    public void turnOffMods() {
        for (Mod m : mods) m.enabled = false;
        applyModTabs();
        saveAsync();
    }

    public File backupDir() { return new File(context.getFilesDir(), "backups"); }

    /** Saves an automatic backup in the background, after any saves already queued. */
    public void backup(String kind) {
        String now = LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString().replace(':', '-');
        String when = kind.equals(Backups.DAILY) ? LocalDate.now().toString() : now;
        ioExecutor.execute(() -> {
            try { Backups.auto(context.getFilesDir(), backupDir(), kind, when); }
            catch (IOException e) { android.util.Log.e("IronPulse","Automatic backup failed",e); }
        });
    }

    private AppRepository(Context ctx) {
        this.context = ctx.getApplicationContext();
        this.gson = newGson();
        load();
    }

    public static AppRepository get(Context ctx) {
        if (instance == null) instance = new AppRepository(ctx);
        return instance;
    }

    /** Drops the singleton so the next get() re-reads from disk (used after import). */
    public static void invalidate() { instance = null; }

    public List<ExerciseData> getExercisesForDate(LocalDate date) {
        return TrainingLog.plannedOn(exercises, date);
    }

    public boolean isRestDay(LocalDate date) {
        // Rest days are recurring by DayOfWeek but only meaningful for today/future
        if (date.isBefore(LocalDate.now())) return false;
        return restDays.contains(date.getDayOfWeek());
    }

    /** Raw weekday check — used by streak logic where past dates must still skip rest days */
    public boolean isRestWeekday(LocalDate date) {
        return restDays.contains(date.getDayOfWeek());
    }

    public boolean isDateComplete(LocalDate date) {
        return TrainingLog.isComplete(getExercisesForDate(date),
                completed.getOrDefault(date, Collections.emptyList()), date.isBefore(LocalDate.now()));
    }

    public void markComplete(LocalDate date, ExerciseData ex, boolean done) {
        List<ExerciseData> list = completed.computeIfAbsent(date, d -> new ArrayList<>());
        // A snapshot, not the live exercise: past days keep the weight and reps of that day
        if (done) { if (!list.contains(ex)) list.add(ex.snapshot()); } else list.remove(ex);
        if (list.isEmpty()) completed.remove(date); // an unticked day is not a training day
        saveAsync();
    }

    /** Adapter feeding live plan data into the pure, unit-tested streak rules. */
    private final StreakCalculator.Schedule schedule = new StreakCalculator.Schedule() {
        @Override public boolean hasPlanned(LocalDate d) { return !getExercisesForDate(d).isEmpty() || isDateComplete(d); }
        @Override public boolean isComplete(LocalDate d) { return isDateComplete(d); }
        @Override public boolean isRestWeekday(LocalDate d) {
            // A past day that was trained counts, even if its weekday has become a rest day since
            return AppRepository.this.isRestWeekday(d)
                    && !(d.isBefore(LocalDate.now()) && isDateComplete(d));
        }
    };

    public int computeStreak() {
        return StreakCalculator.computeStreak(LocalDate.now(), schedule);
    }

    /** Streak that WOULD exist if today is completed — see {@link StreakCalculator}. */
    public int computePotentialStreak() {
        return StreakCalculator.computePotentialStreak(LocalDate.now(), schedule);
    }

    public double estimateVolume(ExerciseData ex) {
        double sets = ex.getSets(), reps = ex.getRepsPerSet();
        if (ex.isBodyweight()) return sets*reps;
        double w=ex.getWeightKg();
        return w>0?w*sets*reps:sets*reps;
    }

    /**
     * Auto-PR detection: if this weight beats the stored record for the same
     * lift (matched by name, case-insensitive), update it and return the record.
     */
    public RecordData checkForNewPR(String exerciseName, double wKg) {
        if (wKg <= 0) return null;
        for (RecordData r : records)
            if (r.getName().equalsIgnoreCase(exerciseName))
                return r.raiseTo(wKg) ? r : null; // one record per lift
        return null;
    }

    /** Corrects a logged set, taking back any PR the old value had set. */
    public void replaceSet(SetLog old, SetLog updated) {
        int i = setLogs.indexOf(old);
        if (i < 0) return;
        setLogs.set(i, updated);
        recomputeRecord(old.getExerciseName());
        checkForNewPR(updated.getExerciseName(), updated.isBodyweight() ? 0 : updated.getWeightKg());
        saveAsync();
    }

    /** Deletes a logged set; the exercise is unticked if that takes it below target. */
    public void deleteSet(ExerciseData ex, SetLog set, int targetSets) {
        int before = TrainingLog.setsFor(setLogs, ex, set.getDate()).size();
        TrainingLog.deleteSet(setLogs, ex, set);
        recomputeRecord(set.getExerciseName());
        if (before == targetSets) markComplete(set.getDate(), ex, false); // saves internally
        else saveAsync();
    }

    private void recomputeRecord(String lift) {
        for (RecordData r : records)
            if (r.getName().equalsIgnoreCase(lift)) {
                r.recompute(TrainingLog.bestWeightKg(setLogs, lift));
                return;
            }
    }

    /** Renames an exercise and carries its logged-set history and PR along with it. */
    public void renameExercise(ExerciseData ex, String newName) {
        String old = ex.getName();
        if (newName == null || newName.trim().isEmpty() || newName.trim().equals(old)) return;
        List<SetLog> mine = new ArrayList<>();
        for (SetLog s : setLogs) if (s.belongsTo(ex)) mine.add(s); // before the name changes
        ex.setName(newName.trim());
        String nu = ex.getName(); // as cleaned by the model
        for (SetLog s : mine) { s.setExerciseName(nu); s.setExerciseId(ex.getId()); }
        for (List<ExerciseData> day : completed.values())
            for (ExerciseData done : day) if (done.equals(ex)) done.setName(nu);
        boolean newHasRecord = false;
        for (RecordData r : records) if (r.getName().equalsIgnoreCase(nu)) newHasRecord = true;
        if (!newHasRecord)
            for (RecordData r : records)
                if (r.getName().equalsIgnoreCase(old)) { r.setName(nu); break; }
        saveAsync();
    }

    public static String classifyExercise(String name) {
        if (name==null) return "Other";
        String n=name.toLowerCase(java.util.Locale.ROOT);
        // Order matters: the specific groups first, so "Leg Press" is Legs (not Push),
        // "Back Squat" is Legs (not Pull) and "Hanging Leg Raise" is Core (not Legs).
        if (n.contains("plank")||n.contains("crunch")||n.contains("abs")||n.contains("core")||n.contains("leg raise")||n.contains("sit-up")||n.contains("twist")) return "Core";
        if (n.contains("squat")||n.contains("leg")||n.contains("calf")||n.contains("lunge")||n.contains("hamstring")||n.contains("glute")||n.contains("hip thrust")) return "Legs";
        if (n.contains("tricep")||n.contains("bicep")||n.contains("skullcrusher")) return "Arms"; // before Push: "Tricep Pushdown"
        if (n.contains("bench")||n.contains("press")||n.contains("chest")||n.contains("push")||n.contains("shoulder")||n.contains("dip")||n.contains("fly")||n.contains("lateral raise")) return "Push";
        if (n.contains("row")||n.contains("pull")||n.contains("lat ")||n.contains("lats")||n.contains("chin")||n.contains("deadlift")||n.contains("back")||n.contains("shrug")) return "Pull";
        if (n.contains("curl")||n.contains("tricep")||n.contains("bicep")||n.contains("extension")||n.contains("skullcrusher")) return "Arms";
        return "Other";
    }

    private final android.os.Handler mainHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable pendingSave = this::saveAsync;

    /** Coalesces rapid-fire saves (e.g. a TextWatcher firing per keystroke) into one. */
    public void saveDebounced() {
        mainHandler.removeCallbacks(pendingSave);
        mainHandler.postDelayed(pendingSave, 400);
    }

    public void saveAsync() {
        // Snapshot all data on the calling (UI) thread so background serialization
        // never races against UI mutations (prevents ConcurrentModificationException
        // and corrupt JSON files).
        final List<ExerciseData> exSnap     = new ArrayList<>(exercises);
        final List<BodyWeightEntry> bwSnap  = new ArrayList<>(bodyEntries);
        final Map<String,String> achSnap    = new HashMap<>(achievements);
        final List<RecordData> recSnap      = new ArrayList<>(records);
        final List<CardioEntry> cardSnap    = new ArrayList<>(cardio);
        final List<SetLog> slSnap           = new ArrayList<>(setLogs);
        final List<String> rdSnap           = new ArrayList<>();
        for (java.time.DayOfWeek d : restDays) rdSnap.add(d.name());
        final List<List<String>> csSnap     = new ArrayList<>();
        for (List<String> c : customSplits) csSnap.add(new ArrayList<>(c));
        final Map<String,List<String>> compSnap = new HashMap<>();
        for (Map.Entry<LocalDate,List<ExerciseData>> e : completed.entrySet()) {
            List<String> names = new ArrayList<>();
            for (ExerciseData ex : e.getValue()) names.add(TrainingLog.encode(ex));
            compSnap.put(e.getKey().toString(), names);
        }
        final List<Food> foodsSnap = new ArrayList<>(savedFoods);
        final Map<String,List<Food>> foodLogSnap = new HashMap<>();
        for (Map.Entry<LocalDate,List<Food>> e : foodLog.entrySet())
            foodLogSnap.put(e.getKey().toString(), new ArrayList<>(e.getValue()));
        final List<Mod> modsSnap = new ArrayList<>(mods);
        final Map<String,Object> prefsSnap = new HashMap<>();
        prefsSnap.put("macroGoals", macroGoals.clone());
        prefsSnap.put("macroActual", macroActual.clone());
        prefsSnap.put("heightCm", heightCm);
        prefsSnap.put("startWeightKg", startWeightKg);
        prefsSnap.put("goalWeightKg", goalWeightKg);
        prefsSnap.put("darkMode", darkMode);
        prefsSnap.put("gender", gender);
        prefsSnap.put("useLbs", useLbs);
        prefsSnap.put("reminderEnabled", reminderEnabled);
        prefsSnap.put("reminderHour", reminderHour);
        prefsSnap.put("reminderMinute", reminderMinute);
        prefsSnap.put("navBar", new ArrayList<>(navBar));
        prefsSnap.put("ownNavBar", new ArrayList<>(ownNavBar));
        prefsSnap.put("navBarMod", navBarMod);

        ioExecutor.execute(() -> {
            saveJson("exercises.json", exSnap);
            saveJson("body.json", bwSnap);
            saveJson("achievements.json", achSnap);
            saveJson("records.json", recSnap);
            saveJson("cardio.json", cardSnap);
            saveJson("setlogs.json", slSnap);
            saveJson("rest_days.json", rdSnap);
            saveJson("custom_splits.json", csSnap);
            saveJson("completed.json", compSnap);
            saveJson("foods.json", foodsSnap);
            saveJson("foodlog.json", foodLogSnap);
            saveJson("prefs.json", prefsSnap);
            saveJson("mods.json", modsSnap);
        });
        // Data just changed — keep any launcher widgets in sync. Main thread: the
        // widget reads the live lists, which only the UI thread mutates.
        mainHandler.post(() -> {
            try { com.ironpulse.widget.WorkoutWidgetProvider.updateAll(context); }
            catch (Exception e) { android.util.Log.e("IronPulse","Widget update failed",e); }
        });
    }

    private void load() {
        List<ExerciseData> ex=loadJson("exercises.json");
        if (ex!=null) exercises.addAll(ex);
        // Migrate pre-id / string-reps records in place
        for (ExerciseData e : exercises) e.normalize();
        List<BodyWeightEntry> bw=loadJson("body.json");
        if (bw!=null) bodyEntries.addAll(bw);
        Map<String,String> ach=loadJson("achievements.json");
        if (ach!=null) achievements.putAll(ach);
        List<RecordData> rec=loadJson("records.json");
        if (rec!=null) records.addAll(rec);
        List<CardioEntry> card=loadJson("cardio.json");
        if (card!=null) cardio.addAll(card);
        List<SetLog> sl=loadJson("setlogs.json");
        if (sl!=null) setLogs.addAll(sl);
        attachLegacySetLogs();
        List<String> rd=loadJson("rest_days.json");
        if (rd!=null) for (String s:rd) { try { restDays.add(java.time.DayOfWeek.valueOf(s)); } catch(Exception ignored) {} }
        List<List<String>> cs=loadJson("custom_splits.json");
        if (cs!=null) customSplits.addAll(cs);
        Map<String,List<String>> comp=loadJson("completed.json");
        if (comp!=null) {
            for (Map.Entry<String,List<String>> e:comp.entrySet()) {
                try {
                    LocalDate date=LocalDate.parse(e.getKey());
                    List<ExerciseData> doneList=new ArrayList<>();
                    Set<String> usedIds=new HashSet<>();
                    for (String entry:e.getValue()) {
                        ExerciseData done=TrainingLog.decode(entry, exercises, usedIds);
                        if (done!=null) doneList.add(done);
                    }
                    if (!doneList.isEmpty()) completed.put(date,doneList);
                } catch(Exception ignored){}
            }
        }
        List<Food> sf=loadJson("foods.json");
        if (sf!=null) savedFoods.addAll(sf);
        Map<String,List<Food>> fl=loadJson("foodlog.json");
        if (fl!=null) for (Map.Entry<String,List<Food>> e:fl.entrySet()) {
            try { foodLog.put(LocalDate.parse(e.getKey()), new ArrayList<>(e.getValue())); } catch(Exception ignored){}
        }
        List<Mod> md=loadJson("mods.json");
        // Checked again: a restored backup could hold a mod that never went through the Mods page
        if (md!=null) for (Mod m:md) { try { ModFile.check(m); mods.add(m); } catch (ModFile.BadMod ignored) {} }
        Map<String,Object> prefs=loadJson("prefs.json");
        if (prefs!=null) {
            Object h=prefs.get("heightCm"); if (h instanceof Number) heightCm=((Number)h).doubleValue();
            Object sw=prefs.get("startWeightKg"); if (sw instanceof Number) startWeightKg=((Number)sw).doubleValue();
            Object gw=prefs.get("goalWeightKg"); if (gw instanceof Number) goalWeightKg=((Number)gw).doubleValue();
            Object d=prefs.get("darkMode"); if (d instanceof Boolean) darkMode=(Boolean)d;
            Object g=prefs.get("gender"); if (g instanceof String) gender=(String)g;
            Object u=prefs.get("useLbs"); if (u instanceof Boolean) useLbs=(Boolean)u;
            Object re=prefs.get("reminderEnabled"); if (re instanceof Boolean) reminderEnabled=(Boolean)re;
            Object rh=prefs.get("reminderHour"); if (rh instanceof Number) reminderHour=((Number)rh).intValue();
            Object rm=prefs.get("reminderMinute"); if (rm instanceof Number) reminderMinute=((Number)rm).intValue();
            Object nb=prefs.get("navBar");
            if (nb instanceof List) { navBar.clear(); for (Object o:(List<?>)nb) if (o instanceof String) navBar.add((String)o); }
            Object on=prefs.get("ownNavBar");
            if (on instanceof List) for (Object o:(List<?>)on) if (o instanceof String) ownNavBar.add((String)o);
            Object nm=prefs.get("navBarMod"); if (nm instanceof String) navBarMod=(String)nm;
            Object mg=prefs.get("macroGoals"); if (mg instanceof List) { List<?> l=(List<?>)mg; for (int i=0;i<Math.min(4,l.size());i++) macroGoals[i]=String.valueOf(l.get(i)); }
            Object ma=prefs.get("macroActual"); if (ma instanceof List) { List<?> l=(List<?>)ma; for (int i=0;i<Math.min(4,l.size());i++) macroActual[i]=String.valueOf(l.get(i)); }
        }
        applyModTabs(); // a mod may have been dropped above
        Units.setUseLbs(useLbs);
        if (records.isEmpty()) seedDefaultRecords();
    }

    /**
     * Logs saved before set logs carried an exercise id get one when exactly one
     * exercise has that name. Ambiguous names keep matching by name — there's no
     * way to tell which of the duplicates they belonged to.
     */
    private void attachLegacySetLogs() {
        Map<String,String> idByName = new HashMap<>();
        Set<String> duplicated = new HashSet<>();
        for (ExerciseData ex : exercises)
            if (idByName.put(ex.getName(), ex.getId()) != null) duplicated.add(ex.getName());
        for (SetLog s : setLogs)
            if (s.getExerciseId() == null && !duplicated.contains(s.getExerciseName()))
                s.setExerciseId(idByName.get(s.getExerciseName())); // null if deleted: stays legacy
    }

    private void seedDefaultRecords() {
        for (String lift : new String[]{"Squat","Bench Press","Deadlift","Overhead Press","Barbell Row"})
            records.add(new RecordData(lift,""));
    }

    /**
     * Blocks until every queued save has hit disk and drops a pending debounced
     * one, so nothing from the current data can land after this returns.
     */
    public void awaitPendingSaves() {
        mainHandler.removeCallbacks(pendingSave);
        try { ioExecutor.submit(() -> {}).get(5, TimeUnit.SECONDS); }
        catch (Exception e) { android.util.Log.e("IronPulse","Pending saves did not finish",e); }
    }

    public void clearAll() {
        awaitPendingSaves();
        for (File f : Backups.list(backupDir())) f.delete(); // "everything" includes the copies
        exercises.clear(); completed.clear(); bodyEntries.clear();
        records.clear(); cardio.clear(); setLogs.clear(); restDays.clear(); customSplits.clear();
        foodLog.clear(); savedFoods.clear(); mods.clear(); applyModTabs(); achievements.clear();
        Arrays.fill(macroGoals,""); Arrays.fill(macroActual,"");
        heightCm = 0; startWeightKg = 0; goalWeightKg = 0;
        gender = ""; // re-asked on next launch
        reminderEnabled = false;
        com.ironpulse.notify.Reminders.cancel(context);
        seedDefaultRecords();
        // Theme and units are kept; everything else is written out empty
        // (which also refreshes the widget).
        saveAsync();
    }

    /** Sum of a macro across today's logged foods. idx: 0=cals 1=protein 2=carbs 3=fats */
    public double todayMacro(int idx) {
        double sum = 0;
        for (Food f : foodLog.getOrDefault(LocalDate.now(), Collections.emptyList())) sum += f.macro(idx);
        return sum;
    }

    /** What each file holds on disk — only touched on the io thread. */
    private final Map<String,String> lastWritten = new HashMap<>();

    private <T> void saveJson(String filename, T data) {
        String json = gson.toJson(data);
        if (json.equals(lastWritten.get(filename))) return; // most saves change one file of thirteen
        // Write to a temp file, flush it to disk, then rename, so neither a crash
        // nor a power cut mid-write can lose the existing data file.
        File target=new File(context.getFilesDir(),filename);
        File tmp=new File(context.getFilesDir(),filename+".tmp");
        try (FileOutputStream out=new FileOutputStream(tmp)) {
            out.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        catch(IOException e) {
            android.util.Log.e("IronPulse","Failed to save "+filename,e);
            tmp.delete(); return;
        }
        if (!tmp.renameTo(target)) {
            target.delete();
            if (!tmp.renameTo(target)) {
                android.util.Log.e("IronPulse","Failed to replace "+filename);
                return;
            }
        }
        lastWritten.put(filename, json);
    }

    private <T> T loadJson(String filename) {
        File f=new File(context.getFilesDir(),filename);
        if (!f.exists()) return null;
        try (Reader r=new FileReader(f)) { return gson.fromJson(r,typeOf(filename)); }
        catch(Exception e) {
            // Any failure, not just bad syntax (a malformed date isn't one): the next
            // save would overwrite the file. Set it aside so it can be recovered by hand.
            android.util.Log.e("IronPulse","Failed to load "+filename+" — moved to .corrupt",e);
            File bad=new File(context.getFilesDir(),filename+".corrupt");
            bad.delete(); f.renameTo(bad); return null;
        }
    }
}

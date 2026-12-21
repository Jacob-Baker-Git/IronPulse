# ModMyGym

_Formerly IronPulse._

A free Android workout, nutrition and body tracker that you can change with
**mods**: small files that change how it looks and is laid out. A website
for sharing them is in [`website/`](website), not online yet. Written in Java. Plan a
weekly training split, log sets against it, track personal records, cardio,
macros and body weight — and get the whole thing scored back at you.

**It has no `INTERNET` permission.** Everything is stored in the app's private
storage on the device. There is no account, no sync, no analytics and no
third-party SDK. Data leaves the phone only in a backup file the user exports
themselves, or through Android's own system backup if the user has it turned on.

## Features

- **Workout plans** — exercises scheduled across weekdays, with rest days, custom split templates and a dynamic date timeline
- **Set logging** — per-set weight and reps, editable afterwards, extra sets beyond the plan, with a rest timer that keeps running when the app is closed
- **Split assessment** — scores your weekly programme out of 100 on push/pull/legs balance, sets per session, training days and rest periods, then explains the score
- **Progress** — history charts (training volume or estimated 1RM), a month heatmap, personal records, and a body-weight trend against a goal
- **Macros** — daily targets, quick-add foods, a macro preset calculator and a 30-day calories-vs-goal chart
- **Plate calculator** — per-side breakdown for a given bar and target weight, in kg or lb
- **Shared workouts** — send your workout templates to a friend as a file, or add theirs
- **Mods** — change colours, fonts, shapes, spacing, icons, the bar and page layouts, or replace the Today screen; see [docs/MODS.md](docs/MODS.md) and the examples in [`mods/`](mods)
- **Awards** — 11 achievements derived from your existing data, with unlock dates that persist even if the streak later breaks
- **Home-screen widget** — current streak and today's progress
- **Backup & restore** — export every data file as a zip, import it back; the app also keeps a week of daily backups on the phone

## Stack

Java 17 · Android Gradle Plugin 8.2.2 · compileSdk/targetSdk 36 · minSdk 26
Material Components 1.11 · RecyclerView · Gson 2.10.1 · JUnit 4.13.2

No dependency injection framework, no charting library, no Room. 54 Java files,
~7,700 lines.

## Architecture

```
com.ironpulse
  data/      AppRepository (singleton, Gson persistence), StreakCalculator,
             TrainingLog, ModFile, WorkoutFile, Backups, Achievements, Units, LocalDate/DayOfWeek type adapters
  model/     ExerciseData, SetLog, BodyWeightEntry, CardioEntry, RecordData, Food, Mod, WorkoutPack
  notify/    reminders, rest timer, quick-log action, boot receiver
  ui/        MainActivity + custom bottom bar, feature pages, 4 custom Canvas views
  widget/    WorkoutWidgetProvider
```

`AppRepository` is the single source of truth: one singleton holding every list
in memory, persisted to 13 JSON files through Gson on a single-thread executor.
`LocalDate` and `DayOfWeek` need custom type adapters because Gson has no
built-in support for `java.time`.

The UI is a `MainActivity` with its own scrollable bottom bar. `Features` lists
every feature once; the user picks which sit on the bar (any number, in any
order, saved in `prefs.json`) and the rest stay one tap away on the ••• page
(`AllFeaturesFragment`), which also leads to Settings. Android's
`BottomNavigationView` caps at five items, hence the custom bar. `MoreFragment`
hosts one page class at a time (`PRsTab`, `MacrosTab`, `AssessmentTab`,
`AwardsTab`, `SettingsTab`, `ModsTab`). Each screen has one filled action; rarer actions sit
behind ⋮ or a long-press (`Dialogs.longPressEditDelete`).

## Key technical decisions

**Zero network permissions, by design.** The manifest requests `VIBRATE`,
`POST_NOTIFICATIONS` and `RECEIVE_BOOT_COMPLETED` — and nothing else. There is no
`INTERNET` permission, so the app is structurally incapable of transmitting user
data, rather than merely promising not to. Backups go through a `FileProvider`,
so the user chooses where each export lands.

**Streak rules live in a class with no Android imports.** `StreakCalculator`
takes a small `Schedule` interface and returns an integer, which makes the
walk-back logic testable on the JVM. The rules are less obvious than they look:
rest days and days with nothing planned are skipped silently so they don't break
a chain, but skipping without limit would let one exercise added today inflate a
streak across a six-month gap — so at most six consecutive skips are allowed.
There is also a `computePotentialStreak` used for "complete today to extend",
and a test asserting the two agree.

**Charts are drawn, not imported.** `HistoryChartView`, `WeightChartView`,
`MonthHeatmapView` and `MacroRingsView` are custom `View` subclasses drawing
directly to `Canvas`. A charting dependency would have been faster to write and
considerably larger; the R8-shrunk release APK is 1.95 MB.

**Exercises are keyed by UUID, not name.** History was originally keyed by
exercise name, so renaming an exercise orphaned its records and two exercises
with the same name collided. Every `ExerciseData` now carries a UUID assigned on
load if missing, and completion snapshots match by ID — which is what made
renaming safe.

**Achievements persist their unlock date.** The rules are evaluated against
current data, but once earned the unlock date is written to `achievements.json`,
so a badge stays earned even if the underlying streak later breaks.

**Notifications survive the process and the reboot.** The rest timer is backed by
`AlarmManager` rather than an in-process countdown, so it fires whether or not
the app is alive; `BootReceiver` re-registers alarms after a restart. The rest
notification carries a "Log set" action that repeats the last set and chains the
next rest without opening the app, and the exercise screen recounts on resume.

**Restyle mods are data, not code.** They come from strangers, so `ModFile` checks every
value before the app uses it, including that text stays readable: a mod that hid
the text would also hide the switch that turns it off. Mods arrive as files the
user picks, so the app still needs no network permission. Themes replace colour
resources at runtime (`ModTheme`), which needs Android 11; fonts, shapes and
spacing are theme overlays and work on every version. Mods change the interface
only: workouts are shared as separate files (`WorkoutFile`).

**Screen mods are code, so they run sealed.** `ModScreen` shows a mod's HTML in a
WebView that can't load, open or store anything. The missing `INTERNET` permission is
the guarantee; a content security policy and a request filter are the second lock. The
page reaches the app through one method, and one touch allows one action. If the page
crashes or freezes, the normal Today comes back. Mods can also be turned off by holding
the app icon.

## Testing

JUnit tests, run on the JVM with no emulator:

```bash
./gradlew test
```

They cover the streak rules (rest-day skips, the six-skip cap, the
potential-streak invariant), that editing or deleting a plan leaves past days
alone, correcting logged sets and the PRs they set, `ExerciseData` parsing and the migration from the
legacy `"3x10"` sets string to canonical integers, and unit-conversion
round-trips, shared workouts, backups, and mod files (bad input, and that the examples in `mods/` load). These are the parts where a silent regression would corrupt stored
data or quietly show the wrong number — the UI is verified by hand.

## Building

Needs JDK 17 or newer. If your default Java is older, set `org.gradle.java.home` in
`~/.gradle/gradle.properties` (per machine), not in this repo.

```bash
./gradlew assembleDebug      # app/build/outputs/apk/debug/
./gradlew assembleRelease    # needs keystore.properties, see below
```

The release build runs R8 with `minifyEnabled` and `shrinkResources`.
`proguard-rules.pro` keeps the Gson model classes, which are otherwise stripped
and take the saved data with them.

Release signing reads `keystore.properties` from the project root
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Both that file and the
keystore are untracked; without them the release build is simply unsigned.

## Privacy

Full policy in [docs/privacy-policy.md](docs/privacy-policy.md). The short
version: everything stays on the device.

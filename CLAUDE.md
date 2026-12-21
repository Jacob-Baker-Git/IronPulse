# ModMyGym (formerly OpenSource Gyms, before that IronPulse) — notes for Claude

Vision: a free, open-source app anyone can change with mods, plus a website
(`website/`, not online yet) to download them and later upload them.

Native Android workout/food/body tracker in Java. No network permission, no
accounts, no third-party SDKs: keep it that way. README.md has the architecture.

## Working with the owner
- Often on an iPhone, so can't run the app there: show screenshots of changed screens.
- Explain git/GitHub steps in plain language, one step at a time.
- One branch and pull request per idea, from an up-to-date `master`. Wait for the
  CI check to pass. Merge only when asked.

## Build and test
- `./gradlew testDebugUnitTest lintDebug assembleDebug` (same as CI). Needs JDK 17+
  and the Android SDK (platform 36, build-tools 34.0.0).
- Cloud sessions need `dl.google.com` allowed for the SDK, and
  `gcp.mirrors.maven.org` for Robolectric's large jars.
- Screens can be rendered without a device: in a throwaway copy, add
  `org.robolectric:robolectric:4.16`, set `unitTests.includeAndroidResources = true`,
  use native graphics mode and draw the activity's decor view to a PNG.
  Robolectric is deliberately not a dependency of this repo.
- Not yet tried on a physical phone since the October 2026 audit fixes.

## Rules that are easy to break
- Past days are a record. `completed` holds snapshots (`ExerciseData.snapshot()`),
  and exercises are equal by id. Plan edits must not change past days or streaks:
  use `setDays(days, from)` when editing.
- Weights are stored in kg; `Units` converts at the UI edge only.
- Put logic in `data/` classes without Android imports (`TrainingLog`,
  `StreakCalculator`, `SplitCheck`) and unit-test it.
- A new data file needs entries in both `DATA_FILES` and `typeOf()` in `AppRepository`.
- Mods are untrusted. Everything except `screens` is data, never code. `ModFile.check()` must cover every new field.
  `Mod` field names are the public file format (docs/MODS.md): don't rename them.
- `ModTheme` uses Material's non-public `ColorResourcesOverride`: re-check themes
  when the Material version changes. Draw with colour resources, not hex values.
- Only the visible name changed. Package, applicationId, FileProvider authority and
  theme names are still `ironpulse`; a new applicationId would be a separate app
  to phones and orphan existing data.
- Screen mods run code, only inside `ModScreen`. The missing INTERNET permission is what
  makes them safe: never add it without rethinking them. New actions go in `modAction`
  (check the value; it's untrusted), `assets/screen.html`, `docs/preview.html` and MODS.md.
- Mods change the UI/UX, not exercises (owner's decision). Workouts are shared as
  separate files (`WorkoutFile`). `ModFile.FEATURES` must match `Features.ALL`.
- Sizes, corners and fonts come from theme attributes (`radiusCard`, `spacePage`…), so
  mods can change them. Toggle bold with `setTypeface(x.getTypeface(), …)`, never null.
- The website (`website/`) shows mods from strangers: escape their text, and offer downloads as
  `.json` only, because a screen mod's `.html` would run on the site's address. After changing a mod
  or the Today page, update `phone.mjs` if needed and run `npm run pictures` (website/README.md).
- "|" is a field separator in completed.json and custom templates.

## Status
- PR #1 (history/streak fixes, editable and extra sets, CI) is merged.
- PR #2 (split detection, goal hint, chart hint) and PR #3 (rename to OpenSource Gyms,
  mods) are merged. #3 contained #2.
- PR #6 (rename to ModMyGym, new icon) and PR #7 (the first website pages) are merged.
- Not on Google Play yet. The upload key in old git history is public: create a
  new one before the first release, never use the old one, never commit the new one.
- The owner tried the example mods on an emulator (Android 15) and said they all work. Still to try
  on a real phone.
- "ModMyGym" is the working name ("exercise your way"): a quick web search found no fitness
  app using it, but Google Play, domains and trademarks are unchecked.
- Not decided: the licence (there is no LICENSE file yet), the repo name, and the
  applicationId, which can't change after the first Play release.
- Mod plan, agreed: 1) restyle mods (PR #4, merged); 2) screen mods: Today only so far,
  with automatic backups and "Turn off all mods"; other pages can follow; 3) the website,
  with a screenshot for every mod: browse and download pages are built, uploading isn't.
- Website, decided by the owner: code in this repo, hosted on GitHub Pages; an account only to
  upload, and the owner approves each mod before it appears. Asked in December
  2026 whether to put it online, they said not yet: publish only when they say so.
- Robolectric has no real WebView: test screen mods by filling in `assets/screen.html` and
  opening it in Chromium.
- Screenshots: Robolectric can't do the in-memory file or theme refresh behind mod themes,
  so it shows the normal colours. That's the simulator, not a bug. Try themes on a phone.
- Suggested, not agreed:
  GPL-3.0 as the licence.
- openGym (github.com/DuarteSantos8/openGym) is a similar open-source project.
- The owner may also have other feature ideas. Suggested, not agreed:
  progression suggestions ("you hit 3×8 at 60 kg last time, try 62.5").

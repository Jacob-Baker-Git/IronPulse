# IronPulse — notes for Claude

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
- "|" is a field separator in completed.json and custom templates.

## Status
- PR #1 (history/streak fixes, editable and extra sets, CI) is merged.
- PR #2: split detection, goal hint, chart hint.
- Not on Google Play yet. The upload key in old git history is public: create a
  new one before the first release, never use the old one, never commit the new one.
- Next: the owner has their own feature ideas; ask for them. Suggested, not agreed:
  progression suggestions ("you hit 3×8 at 60 kg last time, try 62.5").

package com.ironpulse.ui;

import android.content.*;
import android.os.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.ironpulse.R;
import com.ironpulse.data.AppRepository;
import com.ironpulse.data.TrainingLog;
import com.ironpulse.data.Units;
import com.ironpulse.model.*;
import com.ironpulse.notify.Notifications;
import com.ironpulse.notify.RestNotifier;
import com.ironpulse.notify.RestTimerState;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

public class ExerciseDetailActivity extends AppCompatActivity {

    private AppRepository repo;
    private ExerciseData  exercise;
    private LocalDate     date;
    private int           loggedSets = 0;
    private int           targetSets = 0;
    private boolean       paused;
    private int           remainingSec;
    /** Last weight/reps actually logged — what the notification quick-log repeats. */
    private double        lastWKg;
    private int           lastReps;
    private long          lastLogAt;

    private CountDownTimer restCountDown;

    private TextView  titleView, statsView, prevBestView, timerView, historyLabel;
    private LinearLayout historyView;
    private EditText  weightField, repsField;
    private Button    logSetBtn, pauseBtn;

    @Override
    protected void onCreate(Bundle state) {
        // Match the user's theme choice (MainActivity does the same)
        repo = AppRepository.get(this);
        setTheme(repo.darkMode ? R.style.Theme_IronPulse : R.style.Theme_IronPulse_Light);
        super.onCreate(state);
        setContentView(R.layout.activity_exercise_detail);

        // Edge-to-edge: keep content clear of the status/navigation bars
        android.view.View root = findViewById(R.id.detail_root);
        final int basePad = root.getPaddingLeft();
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            androidx.core.graphics.Insets bars = windowInsets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type.systemBars()
                            | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
            v.setPadding(basePad + bars.left, basePad + bars.top,
                    basePad + bars.right, basePad + bars.bottom);
            return androidx.core.view.WindowInsetsCompat.CONSUMED;
        });

        String exId = getIntent().getStringExtra("exercise_id");
        String name = getIntent().getStringExtra("exercise_name");
        String ds   = getIntent().getStringExtra("date");
        try { date = ds != null ? LocalDate.parse(ds) : LocalDate.now(); }
        catch (Exception e) { date = LocalDate.now(); }

        // Stable id first (rename/duplicate-proof), name as the legacy fallback
        java.util.function.Predicate<ExerciseData> wanted =
                ex -> exId != null ? exId.equals(ex.getId()) : ex.getName().equals(name);
        // Past days show the weight and reps recorded that day (and may be of an
        // exercise deleted since); today and later show the live plan.
        if (date.isBefore(LocalDate.now()))
            exercise = repo.completed.getOrDefault(date, Collections.emptyList()).stream()
                    .filter(wanted).findFirst().orElse(null);
        if (exercise == null)
            exercise = repo.exercises.stream().filter(wanted).findFirst().orElse(null);

        titleView    = findViewById(R.id.exercise_title);
        statsView    = findViewById(R.id.exercise_stats);
        prevBestView = findViewById(R.id.prev_best);
        timerView    = findViewById(R.id.timer_label);
        historyView  = findViewById(R.id.set_history);
        historyLabel = findViewById(R.id.set_history_label);
        weightField  = findViewById(R.id.field_weight);
        repsField    = findViewById(R.id.field_reps);
        logSetBtn    = findViewById(R.id.btn_log_set);
        pauseBtn     = findViewById(R.id.btn_pause);

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.weight_field_label))
                .setText("Weight (" + Units.unit() + " or BW)");
        // One filled action (Log set); Pause and Plates stay quiet
        ButtonStyles.log(logSetBtn);
        logSetBtn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
        ButtonStyles.edit(pauseBtn);
        ButtonStyles.edit(findViewById(R.id.btn_plates));
        findViewById(R.id.btn_plates).setOnClickListener(v -> {
            // Prefer what's typed in the weight field, fall back to the plan weight
            double kg = Units.parseToKg(weightField.getText().toString());
            if (kg <= 0 && exercise != null) kg = exercise.getWeightKg();
            PlateCalculator.show(this, kg);
        });

        if (exercise == null) {
            titleView.setText("Exercise not found");
            logSetBtn.setEnabled(false);
            pauseBtn.setVisibility(android.view.View.GONE);
            weightField.setEnabled(false);
            repsField.setEnabled(false);
            timerView.setText("");
            return;
        }

        targetSets = exercise.getSets();
        // Sensible quick-log defaults until the first in-app set overrides them
        lastWKg  = exercise.isBodyweight() ? 0 : exercise.getWeightKg();
        lastReps = exercise.getRepsPerSet();

        // Count sets already logged for this exercise on this date
        loggedSets = TrainingLog.setsFor(repo.setLogs, exercise, date).size();

        refresh();

        // Only allow logging sets for TODAY — past days are a snapshot,
        // future days haven't happened yet
        boolean isToday = date.equals(LocalDate.now());
        if (!isToday) {
            logSetBtn.setEnabled(false);
            logSetBtn.setText(date.isBefore(LocalDate.now()) ? "Past day — view only" : "Future day — view only");
            pauseBtn.setVisibility(android.view.View.GONE);
            timerView.setText("");
            weightField.setEnabled(false);
            repsField.setEnabled(false);
        }

        logSetBtn.setOnClickListener(v -> logSet());
        pauseBtn.setOnClickListener(v -> {
            if (!paused && restCountDown != null) {
                // Actually stop the countdown — not just the display
                paused = true;
                restCountDown.cancel();
                restCountDown = null;
                RestTimerState.clear();
                RestNotifier.cancelAlarm(this);
                RestNotifier.cancel(this);
                setKeepScreenOn(false);
                pauseBtn.setText("Resume");
            } else if (paused && remainingSec > 0) {
                paused = false;
                pauseBtn.setText("Pause");
                RestTimerState.start(exercise.getName(), remainingSec);
                RestNotifier.postCountdown(this, restBundle());
                RestNotifier.scheduleAlarm(this, restBundle());
                startCountdown();
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (exercise == null) return;
        // The notification quick-log may have advanced things while we were away
        int count = TrainingLog.setsFor(repo.setLogs, exercise, date).size();
        if (count != loggedSets) { loggedSets = count; refresh(); }
        // A rest is anchored to wall-clock time — pick it up where it really is.
        if (date.equals(LocalDate.now()) && !paused
                && RestTimerState.isActiveFor(exercise.getName())
                && loggedSets < targetSets) {
            cancelTimer();
            remainingSec = RestTimerState.remainingSeconds();
            pauseBtn.setText("Pause");
            pauseBtn.setVisibility(android.view.View.VISIBLE);
            timerView.setTextColor(getResources().getColor(R.color.accent_2, getTheme()));
            startCountdown();
        }
    }

    /** Everything the quick-log receiver needs to repeat the last set. */
    private android.os.Bundle restBundle() {
        return RestNotifier.extras(exercise.getId(), exercise.getName(), date.toString(),
                lastWKg, lastReps, exercise.getRestSeconds(), targetSets, loggedSets);
    }

    private void refresh() {
        titleView.setText(exercise.getName());
        String w = exercise.isBodyweight() ? "Bodyweight" : Units.fmt(exercise.getWeightKg());

        statsView.setText(w + "  ·  " + exercise.getSets() + "×" + exercise.getRepsPerSet()
                + "  ·  " + WorkoutFragment.restLabel(exercise.getRestSeconds()) + " rest"
                + "  ·  " + Math.min(loggedSets, targetSets) + " of " + targetSets + " sets done"
                + (loggedSets > targetSets ? " +" + (loggedSets - targetSets) : ""));

        // Progressive overload: compare against the most recent earlier session,
        // however long ago it was — skipping a week must not lose the reference.
        LocalDate prevDate = repo.setLogs.stream()
                .filter(s -> s.getExerciseName().equals(exercise.getName())
                          && s.getDate().isBefore(date))
                .map(SetLog::getDate)
                .max(Comparator.naturalOrder()).orElse(null);
        if (prevDate != null) {
            List<SetLog> prev = repo.setLogs.stream()
                    .filter(s -> s.getExerciseName().equals(exercise.getName())
                              && s.getDate().equals(prevDate))
                    .collect(Collectors.toList());
            SetLog best = prev.stream()
                    .max(Comparator.comparingDouble(SetLog::volume))
                    .orElse(prev.get(0));
            long daysAgo = java.time.temporal.ChronoUnit.DAYS.between(prevDate, date);
            String when = daysAgo == 1 ? "yesterday" : daysAgo + " days ago";
            prevBestView.setText("Last time (" + when + "): best set "
                    + (best.isBodyweight() ? "bodyweight" : Units.fmt(best.getWeightKg())) + " × " + best.getReps());
        } else {
            prevBestView.setText("First session — log your sets to start tracking progress");
        }

        if (weightField.getText().toString().isEmpty())
            weightField.setText(exercise.isBodyweight() ? "BW" : Units.num(exercise.getWeightKg()));
        if (repsField.getText().toString().isEmpty())
            repsField.setText(String.valueOf(exercise.getRepsPerSet()));

        boolean isToday = date.equals(LocalDate.now());
        showSets(isToday);

        if (!isToday) return;
        // Past the target the button turns quiet: extra sets are possible, but
        // clearly a different action from finishing the plan
        boolean complete = loggedSets >= targetSets;
        logSetBtn.setText(complete ? "+ Extra set" : "Log set");
        if (complete) ButtonStyles.edit(logSetBtn); else ButtonStyles.log(logSetBtn);
        logSetBtn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
        if (complete) {
            timerView.setText("✓ All sets done");
            timerView.setTextColor(getResources().getColor(R.color.accent, getTheme()));
            pauseBtn.setVisibility(android.view.View.GONE);
        }
    }

    /** One row per logged set; today's can be held to edit or delete. */
    private void showSets(boolean editable) {
        List<SetLog> sets = TrainingLog.setsFor(repo.setLogs, exercise, date);
        historyLabel.setText(editable && !sets.isEmpty()
                ? "SETS THIS SESSION  ·  hold to edit or delete" : "SETS THIS SESSION");
        historyView.removeAllViews();
        if (sets.isEmpty()) historyView.addView(setRow("No sets logged yet"));
        for (SetLog s : sets) {
            TextView row = setRow(s.formatDisplay());
            if (editable) Dialogs.longPressEditDelete(row, () -> showEditSet(s),
                    () -> Dialogs.confirmDelete(this, "set " + s.getSetNumber(), () -> deleteSet(s)));
            historyView.addView(row);
        }
    }

    private TextView setRow(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(15);
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(R.attr.colorTextPrimary, tv, true);
        t.setTextColor(tv.data);
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(44)); // comfortable to press
        return t;
    }

    private void showEditSet(SetLog s) {
        EditText wf = new EditText(this);
        wf.setHint("Weight (" + Units.unit() + " or BW)");
        String shownWeight = s.isBodyweight() ? "BW" : Units.num(s.getWeightKg());
        wf.setText(shownWeight);
        EditText rf = new EditText(this);
        rf.setHint("Reps");
        rf.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        rf.setText(String.valueOf(s.getReps()));
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(24), dp(8), dp(24), 0);
        l.addView(wf); l.addView(rf);
        new android.app.AlertDialog.Builder(this).setTitle("Edit set " + s.getSetNumber()).setView(l)
            .setPositiveButton("Save", (d, w) -> {
                String wt = wf.getText().toString().trim();
                boolean bw = isBodyweight(wt);
                double kg = bw ? 0 : Units.parseToKg(wt);
                if (!bw && kg <= 0) {
                    Toast.makeText(this, "Enter a weight or BW", Toast.LENGTH_SHORT).show();
                    return;
                }
                // Untouched weight: keep the stored value, not its rounded display
                if (wt.equals(shownWeight)) kg = s.getWeightKg();
                SetLog fixed = s.withResult(kg, pi(rf.getText().toString(), s.getReps()), bw);
                repo.replaceSet(s, fixed);
                // The entry fields still hold the typo — don't let the next tap log it again
                if (weightField.getText().toString().trim().equals(shownWeight))
                    weightField.setText(bw ? "BW" : Units.num(kg));
                if (repsField.getText().toString().trim().equals(String.valueOf(s.getReps())))
                    repsField.setText(String.valueOf(fixed.getReps()));
                afterSetsChanged();
            }).setNegativeButton("Cancel", null).show();
    }

    private void deleteSet(SetLog s) {
        boolean wasComplete = loggedSets >= targetSets;
        repo.deleteSet(exercise, s, targetSets);
        afterSetsChanged();
        if (wasComplete && loggedSets < targetSets) {
            timerView.setText("Ready when you are");
            android.util.TypedValue tv = new android.util.TypedValue();
            getTheme().resolveAttribute(R.attr.colorTextMuted, tv, true);
            timerView.setTextColor(tv.data);
        }
    }

    private void afterSetsChanged() {
        List<SetLog> sets = TrainingLog.setsFor(repo.setLogs, exercise, date);
        loggedSets = sets.size();
        // The notification's quick-log repeats the last set — keep it in step
        if (!sets.isEmpty()) {
            SetLog last = sets.get(sets.size() - 1);
            lastWKg = last.isBodyweight() ? 0 : last.getWeightKg();
            lastReps = last.getReps();
        }
        if (RestTimerState.isActiveFor(exercise.getName())) {
            RestNotifier.postCountdown(this, restBundle());
            RestNotifier.scheduleAlarm(this, restBundle());
        }
        refresh();
    }

    private static boolean isBodyweight(String input) {
        return input.isEmpty() || input.equalsIgnoreCase("BW") || input.equalsIgnoreCase("bodyweight");
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void logSet() {
        if (!date.equals(LocalDate.now())) return; // only today is loggable
        // A double tap must not log two sets
        long now = SystemClock.elapsedRealtime();
        if (now - lastLogAt < 600) return;
        lastLogAt = now;

        String  wt   = weightField.getText().toString().trim();
        boolean isBW = isBodyweight(wt);
        double  wKg  = 0;
        if (!isBW) {
            // Input is in the current display unit; storage is always kg
            wKg = Units.parseToKg(wt);
            if (wKg <= 0) wKg = exercise.getWeightKg();
        }
        int reps = pi(repsField.getText().toString(), 10);

        loggedSets++;
        lastWKg = isBW || exercise.isBodyweight() ? 0 : wKg;
        lastReps = reps;
        repo.setLogs.add(new SetLog(date, exercise.getId(), exercise.getName(), loggedSets,
                wKg, reps, isBW || exercise.isBodyweight()));
        RecordData pr = repo.checkForNewPR(exercise.getName(),
                isBW || exercise.isBodyweight() ? 0 : wKg);
        if (pr != null) Toast.makeText(this, "🎉 New PR: " + exercise.getName()
                + " " + Units.fmt(wKg) + "!", Toast.LENGTH_LONG).show();
        boolean complete = loggedSets >= targetSets;
        if (complete) repo.markComplete(date, exercise, true); // saves internally
        else repo.saveAsync();
        // After markComplete, so finishing the day can unlock its streak badge
        for (com.ironpulse.data.Achievements.Def d :
                com.ironpulse.data.Achievements.checkAndUnlock(repo))
            Toast.makeText(this, "🏆 Achievement unlocked: " + d.emoji + " " + d.title,
                    Toast.LENGTH_LONG).show();

        if (complete) {
            cancelTimer();
            RestTimerState.clear();
            RestNotifier.cancelAlarm(this);
            RestNotifier.cancel(this);
            setKeepScreenOn(false);
        } else {
            startRestTimer(exercise.getRestSeconds());
        }
        refresh();
    }

    private void startRestTimer(int totalSec) {
        cancelTimer();
        paused = false;
        remainingSec = totalSec;
        RestTimerState.start(exercise.getName(), totalSec);
        maybeRequestNotifPermission();
        RestNotifier.postCountdown(this, restBundle());
        RestNotifier.scheduleAlarm(this, restBundle());
        pauseBtn.setText("Pause");
        pauseBtn.setVisibility(android.view.View.VISIBLE);
        timerView.setTextColor(getResources().getColor(R.color.accent_2, getTheme()));
        timerView.setText(String.format(Locale.US, "Rest %d:%02d", totalSec / 60, totalSec % 60));
        startCountdown();
    }

    /** (Re)starts the countdown from {@link #remainingSec} — used on start and resume. */
    private void startCountdown() {
        setKeepScreenOn(true); // don't let the screen lock mid-rest
        restCountDown = new CountDownTimer(remainingSec * 1000L, 500) {
            @Override public void onTick(long remaining) {
                remainingSec = (int)(remaining / 1000);
                timerView.setText(String.format(Locale.US, "Rest %d:%02d",
                        remainingSec / 60, remainingSec % 60));
            }
            @Override public void onFinish() {
                remainingSec = 0;
                RestTimerState.clear();
                RestNotifier.cancelAlarm(ExerciseDetailActivity.this);
                RestNotifier.cancel(ExerciseDetailActivity.this);
                setKeepScreenOn(false);
                timerView.setText("Time's up — start your next set!");
                timerView.setTextColor(getResources().getColor(R.color.danger, getTheme()));
                pauseBtn.setVisibility(android.view.View.GONE);
                playBeepAndVibrate();
                restCountDown = null;
            }
        }.start();
    }

    // ── Rest notification + background alarm (delegated to RestNotifier) ────

    private void maybeRequestNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !Notifications.canPost(this)) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7);
        }
    }

    private void setKeepScreenOn(boolean on) {
        if (on) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else    getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void playBeepAndVibrate() {
        // Beep
        try {
            android.media.ToneGenerator tg = new android.media.ToneGenerator(
                    android.media.AudioManager.STREAM_NOTIFICATION, 90);
            // Three short beeps
            tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 300);
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 300);
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 400);
                    new Handler(Looper.getMainLooper()).postDelayed(tg::release, 500);
                }, 400);
            }, 400);
        } catch (Exception ignored) {}

        // Vibrate
        Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        v.vibrate(VibrationEffect.createWaveform(new long[]{0, 200, 100, 200, 100, 300}, -1));
    }

    private void cancelTimer() {
        if (restCountDown != null) { restCountDown.cancel(); restCountDown = null; }
    }

    @Override protected void onDestroy() { cancelTimer(); super.onDestroy(); }

    private int pi(String s, int fb) {
        try { return Math.max(1, Integer.parseInt(s.trim())); } catch (Exception e) { return fb; }
    }
}

package com.ironpulse.ui;
import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.ironpulse.R;
import com.ironpulse.data.AppRepository;
import com.ironpulse.data.ModFile;
import com.ironpulse.data.Units;
import com.ironpulse.model.BodyWeightEntry;
import java.time.LocalDate;
import java.util.*;

public class BodyFragment extends Fragment {
    private AppRepository repo;
    private TextView lastWeighedText, heightBtn;
    private WeightChartView chartView;
    private LinearLayout goalContainer;
    private RecyclerView recycler;
    private EntryAdapter adapter;
    private LinearLayoutManager layoutManager;
    /** Newest-first list backing the log (sorted ascending, then reversed for display). */
    private final List<BodyWeightEntry> sortedAsc = new ArrayList<>();

    private int themeColor(int attr) {
        android.util.TypedValue tv = new android.util.TypedValue();
        requireContext().getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }
    private int color(int res) { return requireContext().getResources().getColor(res, requireContext().getTheme()); }

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inf, @Nullable ViewGroup p, @Nullable Bundle s) {
        repo = AppRepository.get(requireContext());
        View v = inf.inflate(R.layout.fragment_body, p, false);
        lastWeighedText = v.findViewById(R.id.last_weighed);
        heightBtn       = v.findViewById(R.id.btn_set_height);
        chartView       = v.findViewById(R.id.weight_chart);
        goalContainer   = v.findViewById(R.id.goal_container);
        recycler        = v.findViewById(R.id.body_recycler);

        Map<String, View[]> sections = new LinkedHashMap<>();
        sections.put("chart", new View[]{chartView});
        sections.put("goal", new View[]{goalContainer});
        sections.put("entries", new View[]{recycler});
        ModTheme.arrange((ViewGroup) recycler.getParent(), ModFile.sections(repo.mods, "body"), sections);
        ModTheme.keepOnList(v.findViewById(R.id.btn_add_weight), recycler);

        heightBtn.setText(heightLabel());
        heightBtn.setOnClickListener(x -> showHeightDialog());
        v.findViewById(R.id.btn_add_weight).setOnClickListener(x -> showWeightDialog(null));

        // Rare actions live behind ⋮; entries are edited/deleted by long-press
        View menuBtn = v.findViewById(R.id.btn_body_menu);
        menuBtn.setOnClickListener(x -> {
            PopupMenu m = new PopupMenu(requireContext(), menuBtn);
            m.getMenu().add(0, 1, 0, repo.heightCm > 0 ? "Change height" : "Set height");
            if (!repo.bodyEntries.isEmpty()) m.getMenu().add(0, 2, 1, "Clear weight log…");
            m.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1) showHeightDialog();
                else Dialogs.confirm(requireContext(), "Clear weight log",
                        "Delete all " + repo.bodyEntries.size()
                                + " weight entries? This cannot be undone.", "Delete all", () -> {
                    repo.bodyEntries.clear();
                    repo.saveAsync();
                    refresh();
                });
                return true;
            });
            m.show();
        });

        if (chartView != null) {
            chartView.setBackgroundResource(R.drawable.tile_bg); chartView.setClipToOutline(true); // rounded like the cards
            chartView.setBgColor(themeColor(R.attr.colorCardBg));
            chartView.setTextColor(themeColor(R.attr.colorTextMuted));
            // Dragging the graph scrolls the log, which in turn drives the graph.
            chartView.setOnGraphDragListener(points -> {
                if (sortedAsc.isEmpty()) return;
                int rh = dragRowHeight();
                recycler.scrollBy(0, Math.round(points * rh));
            });
        }

        adapter = new EntryAdapter();
        layoutManager = new LinearLayoutManager(requireContext());
        recycler.setLayoutManager(layoutManager);
        recycler.setAdapter(adapter);
        recycler.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                updateGraphFromLog();
            }
        });

        // Cap the log viewport at 5 rows so the chart's green bar underlines a
        // 5-entry window inside the 7-point graph instead of spanning all of it.
        // On screens too short for 5 rows the weight-based height stays as-is.
        recycler.getViewTreeObserver().addOnGlobalLayoutListener(
                new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() {
                if (recycler.getChildCount() == 0) return;
                View first = recycler.getChildAt(0);
                if (first == null || first.getHeight() == 0) return;
                recycler.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                int target = first.getHeight() * 5;
                if (recycler.getHeight() > target) {
                    LinearLayout.LayoutParams lp =
                            (LinearLayout.LayoutParams) recycler.getLayoutParams();
                    lp.height = target;
                    lp.weight = 0;
                    recycler.setLayoutParams(lp);
                    recycler.post(BodyFragment.this::updateGraphFromLog);
                }
            }
        });

        refresh();
        return v;
    }

    @Override public void onResume() { super.onResume(); refresh(); }

    private void refresh() {
        sortedAsc.clear();
        sortedAsc.addAll(repo.bodyEntries);
        sortedAsc.sort(Comparator.comparing(BodyWeightEntry::getDate));

        if (sortedAsc.isEmpty()) {
            lastWeighedText.setText("No entries yet");
            if (chartView != null) chartView.setData(Collections.emptyList());
            if (adapter != null) adapter.notifyDataSetChanged();
            buildGoalBar();
            return;
        }

        if (chartView != null) { chartView.setGoal(repo.goalWeightKg); chartView.setData(sortedAsc); }

        BodyWeightEntry latest = sortedAsc.get(sortedAsc.size() - 1);
        long ago = java.time.temporal.ChronoUnit.DAYS.between(latest.getDate(), LocalDate.now());
        // Future-dated entries would read "-7 days ago" — show the date instead
        String when = ago == 0 ? "today" : ago == 1 ? "yesterday"
                : ago > 1 ? ago + " days ago" : formatDate(latest.getDate());
        lastWeighedText.setText(Units.fmt(latest.getWeightKg()) + "  ·  " + when);

        buildGoalBar();
        if (adapter != null) adapter.notifyDataSetChanged();
        // Align the log with the chart's default (most-recent) window.
        recycler.post(this::updateGraphFromLog);
    }

    // ── Chart <-> log sync ────────────────────────────────────────────────────

    /**
     * Log → graph: report the chronological index range currently visible in the log
     * so the graph can underline it with the green bar and shift its window if needed.
     * The log is newest-first (position 0 = newest), the graph is oldest→newest.
     */
    private void updateGraphFromLog() {
        if (chartView == null || sortedAsc.isEmpty()) return;
        int p = layoutManager.findFirstVisibleItemPosition();
        if (p == RecyclerView.NO_POSITION) return;
        View first = layoutManager.findViewByPosition(p);
        if (first == null || first.getHeight() == 0) return;
        float rowH = first.getHeight();
        float fracTop = -first.getTop() / rowH;          // part of top row scrolled off-screen
        float topRev = p + fracTop;                       // reversed index at the viewport top
        float rows = recycler.getHeight() / rowH;         // how many rows fit
        int n = sortedAsc.size();
        // 5 visible rows = 4 gaps between their points, so the span is (rows - 1).
        float visLast  = (n - 1) - topRev;                // newest visible → right side of graph
        float visFirst = visLast - Math.max(0, rows - 1); // oldest visible → left side of graph
        chartView.setVisibleRange(visFirst, visLast);
    }

    /** Height of a log row, used to map a graph drag onto a log scroll. */
    private int dragRowHeight() {
        int p = layoutManager.findFirstVisibleItemPosition();
        if (p != RecyclerView.NO_POSITION) {
            View v = layoutManager.findViewByPosition(p);
            if (v != null && v.getHeight() > 0) return v.getHeight();
        }
        return dp(48);
    }

    // ── Goal progress bar ──────────────────────────────────────────────────────

    private void buildGoalBar() {
        if (goalContainer == null) return;
        goalContainer.removeAllViews();

        double goal = repo.goalWeightKg;
        goalContainer.setVisibility(View.VISIBLE);
        if (goal <= 0) {
            buildGoalPlaceholder();
            return;
        }

        double start = repo.startWeightKg > 0 ? repo.startWeightKg
                : (sortedAsc.isEmpty() ? 0 : sortedAsc.get(0).getWeightKg());
        double current = sortedAsc.isEmpty() ? start : sortedAsc.get(sortedAsc.size() - 1).getWeightKg();

        float fill;
        if (start == goal) fill = 1f;
        else fill = (float) ((start - current) / (start - goal));
        fill = Math.max(0f, Math.min(1f, fill));
        boolean reached = fill >= 1f;

        // Title row: label + big percent
        LinearLayout titleRow = new LinearLayout(requireContext());
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(requireContext());
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        title.setText("GOAL PROGRESS");
        title.setTextColor(themeColor(R.attr.colorTextMuted)); title.setTextSize(11);
        title.setLetterSpacing(0.08f);
        TextView pct = new TextView(requireContext());
        pct.setText((reached ? "✓ " : "") + String.format(java.util.Locale.US, "%.0f%%", fill * 100));
        pct.setTextColor(color(R.color.accent)); pct.setTextSize(18);
        pct.setTypeface(pct.getTypeface(), android.graphics.Typeface.BOLD);
        titleRow.addView(title); titleRow.addView(pct);
        goalContainer.addView(titleRow);

        // Rounded gradient pill track + fill
        int trackH = dp(18), inset = dp(2);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(trackH / 2f);
        trackBg.setColor(themeColor(R.attr.streakTrack));
        LinearLayout track = new LinearLayout(requireContext());
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setWeightSum(1f);
        track.setBackground(trackBg);
        track.setPadding(inset, inset, inset, inset);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, trackH);
        tlp.setMargins(0, 8, 0, 0); track.setLayoutParams(tlp);

        GradientDrawable fillBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF0E8E5A, 0xFF3BEFA0});
        fillBg.setCornerRadius((trackH - 2 * inset) / 2f);
        View filled = new View(requireContext());
        filled.setBackground(fillBg);
        filled.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, Math.max(0.0001f, fill)));
        track.addView(filled);
        if (fill < 1f) {
            View rest = new View(requireContext());
            rest.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f - fill));
            track.addView(rest);
        }
        goalContainer.addView(track);

        // Labels row: Start • Now • Goal + percent
        LinearLayout labels = new LinearLayout(requireContext());
        labels.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        llp.setMargins(0, 8, 0, 0); labels.setLayoutParams(llp);

        labels.addView(label("Start " + Units.fmt(start), 1f, Gravity.START, themeColor(R.attr.colorTextMuted)));
        labels.addView(label("Goal " + Units.fmt(goal), 1f, Gravity.END, color(R.color.accent)));
        goalContainer.addView(labels);

        // Current weight caption
        TextView now = new TextView(requireContext());
        double remaining = current - goal;
        String dir = (start - goal) >= 0 ? "to lose" : "to gain";
        now.setText(Math.abs(remaining) < 0.05
                ? "Now " + Units.fmt(current) + " — goal reached!"
                : "Now " + Units.fmt(current) + "  ·  " + Units.fmt(Math.abs(remaining)) + " " + dir);
        now.setTextColor(themeColor(R.attr.colorTextMuted)); now.setTextSize(11);
        now.setPadding(0, 6, 0, 0);
        goalContainer.addView(now);
    }

    /** Shown until a goal exists: empty track + how to set one up. */
    private void buildGoalPlaceholder() {
        LinearLayout titleRow = new LinearLayout(requireContext());
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(requireContext());
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        title.setText("GOAL PROGRESS");
        title.setTextColor(themeColor(R.attr.colorTextMuted)); title.setTextSize(11);
        title.setLetterSpacing(0.08f);
        TextView pct = new TextView(requireContext());
        pct.setText("—");
        pct.setTextColor(themeColor(R.attr.colorTextMuted)); pct.setTextSize(18);
        pct.setTypeface(pct.getTypeface(), android.graphics.Typeface.BOLD);
        titleRow.addView(title); titleRow.addView(pct);
        goalContainer.addView(titleRow);

        int trackH = dp(18);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(trackH / 2f);
        trackBg.setColor(themeColor(R.attr.streakTrack));
        View track = new View(requireContext());
        track.setBackground(trackBg);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, trackH);
        tlp.setMargins(0, 8, 0, 0); track.setLayoutParams(tlp);
        goalContainer.addView(track);

        TextView hint = new TextView(requireContext());
        hint.setText("To use the goal bar, enter your weights in Food → Daily targets → Calculator.");
        hint.setTextColor(themeColor(R.attr.colorTextMuted)); hint.setTextSize(11);
        hint.setPadding(0, 6, 0, 0);
        goalContainer.addView(hint);
    }

    private TextView label(String text, float weight, int gravity, int color) {
        TextView t = new TextView(requireContext());
        t.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight));
        t.setText(text); t.setTextColor(color); t.setTextSize(11); t.setGravity(gravity);
        return t;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    // ── Entry log adapter (newest first) ───────────────────────────────────────

    private class EntryAdapter extends RecyclerView.Adapter<EntryAdapter.VH> {
        class VH extends RecyclerView.ViewHolder {
            LinearLayout row; TextView date, val; View divider;
            VH(LinearLayout container) { super(container);
                row = (LinearLayout) ((LinearLayout) container).getChildAt(0);
                date = (TextView) row.getChildAt(0);
                val  = (TextView) row.getChildAt(1);
                divider = container.getChildAt(1);
            }
        }

        @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup parent, int t) {
            LinearLayout container = new LinearLayout(requireContext());
            container.setOrientation(LinearLayout.VERTICAL);
            container.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(14), 0, dp(14));
            row.setGravity(Gravity.CENTER_VERTICAL);

            TextView dv = new TextView(requireContext());
            dv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f));
            dv.setTextSize(13);
            TextView vv = new TextView(requireContext());
            vv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f));
            vv.setTextSize(12);
            row.addView(dv); row.addView(vv);
            container.addView(row);

            View div = new View(requireContext());
            div.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1));
            container.addView(div);
            return new VH(container);
        }

        @Override public void onBindViewHolder(@NonNull VH h, int pos) {
            // Display newest first
            BodyWeightEntry e = sortedAsc.get(sortedAsc.size() - 1 - pos);
            int textPrimary = themeColor(R.attr.colorTextPrimary);
            int textMuted   = themeColor(R.attr.colorTextMuted);
            h.date.setTextColor(textPrimary);
            h.date.setText(formatDate(e.getDate()));

            double hm = repo.heightCm / 100.0;
            StringBuilder val = new StringBuilder(Units.fmt(e.getWeightKg()));
            if (hm > 0) {
                double bmi = e.getWeightKg() / (hm * hm);
                String cat = bmi < 18.5 ? "Underweight" : bmi < 25 ? "Normal" : bmi < 30 ? "Overweight" : "Obese";
                val.append(String.format(java.util.Locale.US, "  ·  BMI %.1f (%s)", bmi, cat));
            }
            h.val.setTextColor(textMuted);
            h.val.setText(val.toString());
            h.divider.setBackgroundColor(themeColor(R.attr.colorBorder));

            h.itemView.setOnClickListener(x -> showWeightDialog(e));
            Dialogs.longPressEditDelete(h.itemView, () -> showWeightDialog(e), () ->
                    Dialogs.confirmDelete(requireContext(), "the entry for " + formatDate(e.getDate())
                            + " (" + Units.fmt(e.getWeightKg()) + ")", () -> {
                        repo.bodyEntries.remove(e);
                        repo.saveAsync();
                        refresh();
                    }));
        }

        @Override public int getItemCount() { return sortedAsc.size(); }
    }

    private String formatDate(LocalDate d) {
        return d.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM yyyy", java.util.Locale.ENGLISH));
    }

    private String heightLabel() {
        return repo.heightCm > 0 ? String.format(java.util.Locale.US, "%.0f cm  ›", repo.heightCm) : "Set height  ›";
    }

    /** Pass null to add a new entry, pass existing entry to edit it */
    private void showWeightDialog(BodyWeightEntry existing) {
        boolean isEdit = existing != null;
        EditText df = new EditText(requireContext());
        df.setText(isEdit ? existing.getDate().toString() : LocalDate.now().toString());
        Dialogs.attachDatePicker(df);

        EditText wf = new EditText(requireContext());
        wf.setHint("Weight (" + Units.unit() + ")");
        wf.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (isEdit) wf.setText(Units.num(existing.getWeightKg()));

        LinearLayout l = new LinearLayout(requireContext());
        l.setOrientation(LinearLayout.VERTICAL); l.setPadding(48, 24, 48, 8);
        TextView dateLbl = new TextView(requireContext());
        dateLbl.setText("Date"); dateLbl.setTextColor(themeColor(R.attr.colorTextPrimary));
        TextView weightLbl = new TextView(requireContext());
        weightLbl.setText("Weight (" + Units.unit() + ")"); weightLbl.setTextColor(themeColor(R.attr.colorTextPrimary));
        l.addView(dateLbl); l.addView(df);
        l.addView(weightLbl); l.addView(wf);

        new AlertDialog.Builder(requireContext())
            .setTitle(isEdit ? "Edit Entry" : "Log Weight")
            .setView(l)
            .setPositiveButton("Save", (d, w) -> {
                try {
                    LocalDate date = LocalDate.parse(df.getText().toString().trim());
                    double kg = Units.parseToKg(wf.getText().toString());
                    if (kg <= 0 || kg > 700) throw new NumberFormatException();
                    Runnable commit = () -> {
                        if (isEdit) repo.bodyEntries.remove(existing);
                        repo.bodyEntries.removeIf(e -> e.getDate().equals(date) && e != existing);
                        repo.bodyEntries.add(new BodyWeightEntry(date, kg));
                        repo.saveAsync(); refresh();
                    };
                    // One entry per day — warn before overwriting an existing one
                    BodyWeightEntry dup = null;
                    for (BodyWeightEntry e2 : repo.bodyEntries)
                        if (e2.getDate().equals(date) && e2 != existing) { dup = e2; break; }
                    if (dup != null) {
                        Dialogs.confirm(requireContext(), "Replace entry",
                                String.format(java.util.Locale.US, "You already logged %s on %s. Replace it with %s?",
                                        Units.fmt(dup.getWeightKg()), formatDate(date), Units.fmt(kg)), "Replace", commit);
                    } else {
                        commit.run();
                    }
                } catch (Exception e) {
                    Toast.makeText(requireContext(), "Invalid input", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void showHeightDialog() {
        EditText f = new EditText(requireContext());
        f.setHint("Height in cm  e.g. 178");
        f.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (repo.heightCm > 0) f.setText(String.valueOf((int) repo.heightCm));
        new AlertDialog.Builder(requireContext()).setTitle("Set Height").setView(f)
            .setPositiveButton("Save", (d, w) -> {
                try {
                    double cm = Double.parseDouble(f.getText().toString().trim().replace(",", "."));
                    if (cm <= 0 || cm > 300) throw new NumberFormatException();
                    repo.heightCm = cm;
                    repo.saveAsync();
                    heightBtn.setText(heightLabel());
                    refresh();
                } catch (Exception e) {
                    Toast.makeText(requireContext(), "Invalid height", Toast.LENGTH_SHORT).show();
                }
            }).setNegativeButton("Cancel", null).show();
    }
}

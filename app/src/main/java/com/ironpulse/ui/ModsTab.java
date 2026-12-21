package com.ironpulse.ui;

import android.app.AlertDialog;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.ironpulse.R;
import com.ironpulse.data.Backups;
import com.ironpulse.data.ModFile;
import com.ironpulse.model.Mod;
import java.util.ArrayList;
import java.util.List;

/** Mods page: add a mod file, switch mods on and off, share them. */
class ModsTab {
    private final MoreFragment host;

    ModsTab(MoreFragment host) { this.host = host; }

    void build(LinearLayout c) {
        TextView intro = new TextView(host.requireContext());
        intro.setText("Mods are small files that change the app: colours, fonts, shapes, "
                + "the bottom bar, what each page shows, or a whole new Today screen. "
                + "They can't go online or send your data anywhere.");
        intro.setTextColor(host.themeColor(R.attr.colorTextMuted));
        intro.setTextSize(14);
        c.addView(intro);
        host.sp(c, 16);

        host.btn(c, "Add a mod", host.color(R.color.accent))
                .setOnClickListener(v -> host.modPicker.launch(new String[]{"*/*"})); // file apps disagree on .json's type
        host.sp(c, 14);
        host.hdr(c, "YOUR MODS" + (host.repo.mods.isEmpty() ? "" : "  ·  tap for details"));
        if (host.repo.mods.isEmpty()) {
            TextView none = new TextView(host.requireContext());
            none.setText("None yet. Download a mod file, then tap Add a mod.");
            none.setTextColor(host.themeColor(R.attr.colorTextMuted));
            none.setTextSize(14);
            c.addView(none);
        }
        if (ModFile.anyOn(host.repo.mods)) {
            TextView off = new TextView(host.requireContext());
            off.setText("Turn off all mods");
            off.setTextColor(host.color(R.color.accent));
            off.setTextSize(14);
            off.setPadding(host.dp(2), host.dp(4), 0, host.dp(16));
            off.setOnClickListener(v -> { host.repo.turnOffMods(); host.requireActivity().recreate(); });
            c.addView(off);
        }
        List<Mod> sorted = new ArrayList<>(host.repo.mods); // the stored order decides which theme wins
        sorted.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        for (Mod m : sorted) c.addView(modRow(m));
    }

    private LinearLayout modRow(Mod m) {
        LinearLayout row = host.row();
        LinearLayout text = new LinearLayout(host.requireContext());
        text.setOrientation(LinearLayout.VERTICAL);
        text.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = host.tv(m.name);
        name.setTextSize(15);
        TextView sub = new TextView(host.requireContext());
        sub.setText(ModFile.contents(m) + themeNote(m));
        sub.setTextColor(host.themeColor(R.attr.colorTextMuted));
        sub.setTextSize(13);
        text.addView(name);
        text.addView(sub);
        Switch s = new Switch(host.requireContext());
        s.setChecked(m.enabled);
        s.setContentDescription(m.name);
        s.setOnCheckedChangeListener((b, on) -> {
            ModFile.setEnabled(host.repo.mods, m, on);
            applied();
        });
        row.addView(text);
        row.addView(s);
        row.setOnClickListener(v -> showDetails(m));
        return row;
    }

    private String themeNote(Mod m) {
        if (m.theme == null) return "";
        if (!ModTheme.supported()) return "\nIts colours need Android 11 or newer";
        return m.enabled && ModFile.themeMod(host.repo.mods) != m ? "\nAnother mod's colours are showing" : "";
    }

    /** Saves, then redraws the whole app: a mod can touch every screen. */
    private void applied() {
        host.repo.applyModTabs();
        host.repo.saveAsync();
        host.requireActivity().recreate();
    }

    private String describe(Mod m) {
        StringBuilder sb = new StringBuilder();
        if (m.author != null) sb.append("By ").append(m.author).append('\n');
        if (m.version != null) sb.append("Version ").append(m.version).append('\n');
        sb.append("Changes: ").append(ModFile.contents(m));
        if (m.description != null) sb.append("\n\n").append(m.description);
        if (m.screens != null)
            sb.append("\n\nThis mod runs its own code to draw Today. It can see your exercises, this week and "
                    + "today's food totals, and tick exercises when you tap. It can't go online or send anything.");
        return sb.toString();
    }

    private void showDetails(Mod m) {
        new AlertDialog.Builder(host.requireContext())
            .setTitle(m.name)
            .setMessage(describe(m))
            .setPositiveButton("Share", (d, w) -> share(m))
            .setNeutralButton("Remove", (d, w) ->
                Dialogs.confirm(host.requireContext(), "Remove mod",
                    "Remove \"" + m.name + "\"? Your workouts and other data aren't affected.",
                    "Remove", () -> { host.repo.mods.remove(m); applied(); }))
            .setNegativeButton("Close", null).show();
    }

    // ── Adding ───────────────────────────────────────────────────────────────

    /** Called with the file the user picked. */
    void add(Uri uri) {
        Mod m;
        try { m = ModFile.parse(SharedFiles.read(host.requireContext(), uri)); }
        catch (ModFile.BadMod e) { problem("Can't add this mod", e.getMessage()); return; }
        catch (Exception e) { problem("Can't add this mod", "The file couldn't be opened."); return; }
        boolean update = false;
        for (Mod old : host.repo.mods) if (old.id.equals(m.id)) update = true;
        Dialogs.confirm(host.requireContext(), (update ? "Replace " : "Add ") + m.name + "?",
                describe(m) + (update ? "\n\nThis replaces the copy you already have." : ""),
                update ? "Replace" : "Add", () -> {
                    if (m.screens != null) host.repo.backup(Backups.BEFORE_MOD);
                    ModFile.install(host.repo.mods, m);
                    applied();
                });
    }

    private void problem(String title, String message) {
        new AlertDialog.Builder(host.requireContext()).setTitle(title).setMessage(message)
            .setPositiveButton("OK", null).show();
    }

    private void share(Mod m) {
        try { SharedFiles.shareJson(host.requireContext(), m.id + ".json", ModFile.toJson(m), "Share mod"); }
        catch (Exception e) {
            Toast.makeText(host.requireContext(), "Share failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}

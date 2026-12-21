package com.ironpulse.ui;

import android.app.AlertDialog;
import android.net.Uri;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.ironpulse.R;
import com.ironpulse.data.ModFile;
import com.ironpulse.model.Mod;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Mods page: add a mod file, switch mods on and off, share your own. */
class ModsTab {
    private final MoreFragment host;

    ModsTab(MoreFragment host) { this.host = host; }

    void build(LinearLayout c) {
        TextView intro = new TextView(host.requireContext());
        intro.setText("Mods are small files that change the app: colours, tab names, workouts and foods. "
                + "They can't run code or see your data.");
        intro.setTextColor(host.themeColor(R.attr.colorTextMuted));
        intro.setTextSize(14);
        c.addView(intro);
        host.sp(c, 16);

        host.btn(c, "Add a mod", host.color(R.color.accent))
                .setOnClickListener(v -> host.modPicker.launch(new String[]{"*/*"})); // file apps disagree on .json's type
        Button share = host.btn(c, "Share my workouts & foods as a mod", host.color(R.color.accent));
        ButtonStyles.edit(share);
        share.setPadding(share.getPaddingLeft(), host.dp(13), share.getPaddingRight(), host.dp(13));
        share.setOnClickListener(v -> showCreate());

        host.sp(c, 14);
        host.hdr(c, "YOUR MODS" + (host.repo.mods.isEmpty() ? "" : "  ·  tap for details"));
        if (host.repo.mods.isEmpty()) {
            TextView none = new TextView(host.requireContext());
            none.setText("None yet. Download a mod file, then tap Add a mod.");
            none.setTextColor(host.themeColor(R.attr.colorTextMuted));
            none.setTextSize(14);
            c.addView(none);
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
        if (!ModTheme.supported()) return "\nTheme needs Android 11 or newer";
        return m.enabled && ModFile.themeMod(host.repo.mods) != m ? "\nAnother mod's theme is showing" : "";
    }

    /** Saves, then redraws the whole app: colours and tab names are everywhere. */
    private void applied() {
        host.repo.saveAsync();
        host.requireActivity().recreate();
    }

    private String describe(Mod m) {
        StringBuilder sb = new StringBuilder();
        if (m.author != null) sb.append("By ").append(m.author).append('\n');
        if (m.version != null) sb.append("Version ").append(m.version).append('\n');
        sb.append("Changes: ").append(ModFile.contents(m));
        if (m.description != null) sb.append("\n\n").append(m.description);
        return sb.toString();
    }

    private void showDetails(Mod m) {
        new AlertDialog.Builder(host.requireContext())
            .setTitle(m.name)
            .setMessage(describe(m))
            .setPositiveButton("Share", (d, w) -> share(m))
            .setNeutralButton("Remove", (d, w) ->
                Dialogs.confirm(host.requireContext(), "Remove mod",
                    "Remove \"" + m.name + "\"? Workouts and foods you've already added from it stay.",
                    "Remove", () -> { host.repo.mods.remove(m); applied(); }))
            .setNegativeButton("Close", null).show();
    }

    // ── Adding ───────────────────────────────────────────────────────────────

    /** Called with the file the user picked. */
    void add(Uri uri) {
        Mod m;
        try { m = ModFile.parse(read(uri)); }
        catch (ModFile.BadMod e) { problem("Can't add this mod", e.getMessage()); return; }
        catch (Exception e) { problem("Can't add this mod", "The file couldn't be opened."); return; }
        boolean update = false;
        for (Mod old : host.repo.mods) if (old.id.equals(m.id)) update = true;
        Dialogs.confirm(host.requireContext(), (update ? "Replace " : "Add ") + m.name + "?",
                describe(m) + (update ? "\n\nThis replaces the copy you already have." : ""),
                update ? "Replace" : "Add", () -> { ModFile.install(host.repo.mods, m); applied(); });
    }

    private String read(Uri uri) throws Exception {
        try (InputStream in = host.requireContext().getContentResolver().openInputStream(uri)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                if (out.size() > ModFile.MAX_BYTES) return ""; // far too big to be a mod
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private void problem(String title, String message) {
        new AlertDialog.Builder(host.requireContext()).setTitle(title).setMessage(message)
            .setPositiveButton("OK", null).show();
    }

    // ── Sharing ──────────────────────────────────────────────────────────────

    private void showCreate() {
        if (host.repo.customSplits.isEmpty() && host.repo.savedFoods.isEmpty()) {
            problem("Nothing to share yet", "Save a workout first (Today → ⋮ → templates → Save today's exercises), "
                    + "or save a food on the Food page.");
            return;
        }
        EditText name = new EditText(host.requireContext());
        name.setHint("Mod name  e.g. My Push Pull Legs");
        EditText author = new EditText(host.requireContext());
        author.setHint("Your name or nickname (optional)");
        LinearLayout l = new LinearLayout(host.requireContext());
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(host.dp(24), host.dp(8), host.dp(24), 0);
        l.addView(name);
        l.addView(author);
        new AlertDialog.Builder(host.requireContext())
            .setTitle("Share as a mod")
            .setMessage("Includes your saved workout templates (with their weights) and saved foods. "
                    + "Your history, body weight and food log are not included.")
            .setView(l)
            .setPositiveButton("Share", (d, w) -> {
                try {
                    share(ModFile.fromSaved(name.getText().toString(), author.getText().toString(),
                            host.repo.customSplits, host.repo.savedFoods));
                } catch (ModFile.BadMod e) { problem("Can't make this mod", e.getMessage()); }
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void share(Mod m) {
        try {
            File f = new File(host.requireContext().getCacheDir(), m.id + ".json");
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(ModFile.toJson(m).getBytes(StandardCharsets.UTF_8));
            }
            host.shareFile(f, "application/json", "Share mod");
        } catch (Exception e) {
            Toast.makeText(host.requireContext(), "Share failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}

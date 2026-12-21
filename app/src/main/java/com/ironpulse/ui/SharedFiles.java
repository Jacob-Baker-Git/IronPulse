package com.ironpulse.ui;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.core.content.FileProvider;
import com.ironpulse.data.ModFile;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Files in and out of the app: the share sheet, and small text files the user picks. */
final class SharedFiles {
    private SharedFiles() {}

    /** Hands a file from the cache dir to the share sheet. */
    static void share(Context c, File file, String mime, String title) {
        Uri uri = FileProvider.getUriForFile(c, "com.ironpulse.fileprovider", file);
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType(mime)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        c.startActivity(Intent.createChooser(send, title));
    }

    static void shareJson(Context c, String fileName, String json, String title) throws IOException {
        File f = new File(c.getCacheDir(), fileName);
        try (FileOutputStream out = new FileOutputStream(f)) { out.write(json.getBytes(StandardCharsets.UTF_8)); }
        share(c, f, "application/json", title);
    }

    /** The picked file as text, or "" if it's far too big to be one of ours. */
    static String read(Context c, Uri uri) throws IOException {
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("no stream");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                if (out.size() > ModFile.MAX_BYTES) return "";
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}

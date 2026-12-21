package com.ironpulse.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebViewRenderProcess;
import android.webkit.WebViewRenderProcessClient;
import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import com.ironpulse.R;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

/**
 * Runs a mod's own page. The code comes from strangers, so the page is sealed:
 * it can't load, open or store anything, and reaches the app only through
 * {@link Bridge#send}, where one touch allows one action. The app having no INTERNET
 * permission is what guarantees nothing gets out; the rest is a second lock.
 */
@SuppressLint("ViewConstructor")
final class ModScreen extends WebView {
    interface Host {
        /** Something the user asked for by touching the page. The value is untrusted. */
        void onAction(String action, String value);
        /** The page has an error; it may still work. */
        void onError(String message);
        /** The page crashed or froze, and is already gone. */
        void onGone();
    }

    private static final long TOUCH_MS = 1500;

    private final Host host;
    private String data;
    private boolean ready, failed;
    /** Set by a touch, cleared by the action it allows. */
    private boolean touched;
    private long touchedAt;

    /** Throws if the phone has no working WebView. */
    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    ModScreen(Context c, String html, Host host) throws IOException {
        super(c);
        this.host = host;
        setBackgroundColor(colour(R.attr.colorScreenBg));
        WebSettings s = getSettings();
        s.setJavaScriptEnabled(true);
        s.setBlockNetworkLoads(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        setWebViewClient(new Sealed());
        if (Build.VERSION.SDK_INT >= 29) stopWhenFrozen();
        addJavascriptInterface(new Bridge(), "__app");
        // No base address: the page gets an origin of its own, without storage
        loadDataWithBaseURL(null, page(c, html), "text/html", "utf-8", null);
    }

    /** The page gets this now and after every change. */
    void update(String json) {
        data = json;
        if (ready) evaluateJavascript("__update(" + json + ")", null);
    }

    void close() {
        if (getParent() != null) ((ViewGroup) getParent()).removeView(this);
        destroy();
    }

    private String page(Context c, String html) throws IOException {
        String shell;
        try (InputStream in = c.getAssets().open("screen.html");
             Scanner all = new Scanner(in, "UTF-8").useDelimiter("\\A")) { shell = all.next(); }
        android.util.TypedValue font = new android.util.TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.fontFamily, font, true);
        String theme = "color-scheme: " + (com.ironpulse.data.AppRepository.get(c).darkMode ? "dark" : "light")
                + css("background", R.attr.colorScreenBg) + css("card", R.attr.colorCardBg)
                + css("panel", R.attr.colorPanelBg) + css("text", R.attr.colorTextPrimary)
                + css("muted", R.attr.colorTextMuted) + css("border", R.attr.colorBorder)
                + "; --accent: " + hex(c.getColor(R.color.accent)) + "; --on-accent: " + hex(c.getColor(R.color.on_accent))
                + "; --radius: " + Math.round(ModTheme.dimen(c, R.attr.radiusCard) / getResources().getDisplayMetrics().density) + "px"
                + "; --font: " + (font.string == null ? "sans-serif" : font.string) + ";";
        return shell.replace("/*THEME*/", theme).replace("<!--MOD-->", html);
    }

    private String css(String name, int attr) { return "; --" + name + ": " + hex(colour(attr)); }

    private static String hex(int colour) { return String.format(java.util.Locale.ROOT, "#%06X", colour & 0xFFFFFF); }

    private int colour(int attr) {
        android.util.TypedValue tv = new android.util.TypedValue();
        getContext().getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }

    // ── One touch, one action ────────────────────────────────────────────────

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        // From the moment the finger lands (a hold acts before it lifts) until shortly after it lifts
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) touched = true;
        touchedAt = SystemClock.uptimeMillis();
        return super.onTouchEvent(e);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) touched = true;
        touchedAt = SystemClock.uptimeMillis();
        return super.dispatchKeyEvent(e);
    }

    /** So a mod can't tick, untick or open things by itself. */
    private boolean useTouch() {
        boolean ok = touched && SystemClock.uptimeMillis() - touchedAt < TOUCH_MS;
        touched = false;
        // A screen reader clicks without touching the page
        AccessibilityManager am = getContext().getSystemService(AccessibilityManager.class);
        return ok || am != null && am.isTouchExplorationEnabled();
    }

    private final class Bridge {
        /** Called on WebView's own thread. */
        @JavascriptInterface public void send(String action, String value) {
            post(() -> {
                if (getParent() == null || action == null || value == null) return;
                if (action.equals("error")) {
                    if (failed) return; // one message per page is enough
                    failed = true;
                    host.onError(value.length() > 160 ? value.substring(0, 160) + "…" : value);
                } else if (useTouch()) host.onAction(action, value);
            });
        }
    }

    // ── The seal ─────────────────────────────────────────────────────────────

    private final class Sealed extends WebViewClient {
        /** No links, other apps, phone numbers or redirects. */
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }

        /** Everything a page needs is inside its file. The page itself arrives as a data: address. */
        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            String scheme = r.getUrl().getScheme();
            if ("data".equals(scheme) || "about".equals(scheme)) return null; // load as normal
            return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream("".getBytes(StandardCharsets.UTF_8)));
        }

        @Override public void onPageFinished(WebView v, String url) {
            ready = true;
            if (data != null) update(data);
        }

        /** Without this, a crash in the page would take the app down with it. */
        @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            close();
            host.onGone();
            return true;
        }
    }

    @RequiresApi(29)
    private void stopWhenFrozen() {
        setWebViewRenderProcessClient(new WebViewRenderProcessClient() {
            @Override public void onRenderProcessUnresponsive(@NonNull WebView v, WebViewRenderProcess p) {
                if (p != null) p.terminate(); // ends in onRenderProcessGone
            }
            @Override public void onRenderProcessResponsive(@NonNull WebView v, WebViewRenderProcess p) {}
        });
    }
}

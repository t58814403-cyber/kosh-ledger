package app.kosh.ledger;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.CancellationSignal;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public class MainActivity extends Activity {
    // The app screens live here. Changes pushed to GitHub reach the phone automatically.
    private static final String LIVE_URL =
            "https://raw.githubusercontent.com/t58814403-cyber/kosh-ledger/main/web/index.html";
    // Fixed origin so saved data stays put no matter where the screens came from.
    private static final String BASE_URL = "https://account-ledger.app/";
    private static final String MARKER = "<title>Account Ledger</title>";
    private static final int PICK_FILE = 42;

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private String currentHtml = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setTextZoom(100);
        web.setBackgroundColor(0xFF000000);
        web.addJavascriptInterface(new Bridge(), "KoshAndroid");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                if (url.startsWith(BASE_URL)) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(Intent.createChooser(i, "Choose backup"), PICK_FILE);
                return true;
            }
        });
        showLatest();
        checkForUpdate();
    }

    private File liveFile() { return new File(getFilesDir(), "live.html"); }

    private void showLatest() {
        String html = null;
        try {
            File f = liveFile();
            if (f.exists()) html = read(new FileInputStream(f));
        } catch (Exception ignored) { }
        if (html == null || !html.contains(MARKER)) {
            try { html = read(getAssets().open("index.html")); } catch (Exception e) { html = "<p>Could not load the app.</p>"; }
        }
        currentHtml = html;
        web.loadDataWithBaseURL(BASE_URL, html, "text/html", "utf-8", null);
    }

    private void checkForUpdate() {
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(LIVE_URL + "?t=" + System.currentTimeMillis()).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(15000);
                c.setUseCaches(false);
                if (c.getResponseCode() != 200) return;
                String html = read(c.getInputStream());
                if (!html.contains(MARKER) || html.equals(currentHtml)) return;
                try (FileOutputStream os = new FileOutputStream(liveFile())) {
                    os.write(html.getBytes(StandardCharsets.UTF_8));
                }
                runOnUiThread(() -> web.evaluateJavascript("window.ledgerUpdateReady && window.ledgerUpdateReady()", null));
            } catch (Exception ignored) { }
        }).start();
    }

    private static String read(InputStream in) throws Exception {
        try (InputStream is = in; ByteArrayOutputStream bo = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == PICK_FILE && fileCallback != null) {
            Uri[] r = (res == RESULT_OK && data != null && data.getData() != null) ? new Uri[]{data.getData()} : null;
            fileCallback.onReceiveValue(r);
            fileCallback = null;
        }
    }

    @Override
    protected void onPause() { super.onPause(); if (web != null) web.onPause(); }

    @Override
    protected void onResume() { super.onResume(); if (web != null) web.onResume(); }

    private boolean prompting = false;

    private void bioResult(boolean ok, String msg) {
        prompting = false;
        web.evaluateJavascript("window.ledgerBioResult && window.ledgerBioResult(" + ok + "," + JSONObject.quote(msg == null ? "" : msg) + ")", null);
    }

    // Waits until the app window is fully on screen; Android refuses the prompt before that.
    private void showPrompt(int attempt) {
        if (Build.VERSION.SDK_INT < 29) { bioResult(false, "Fingerprint needs Android 10 or newer."); return; }
        if (prompting) return;
        if (!hasWindowFocus() || isFinishing()) {
            if (attempt < 20) web.postDelayed(() -> showPrompt(attempt + 1), 150);
            else bioResult(false, "");
            return;
        }
        prompting = true;
        try {
            BiometricPrompt.Builder b = new BiometricPrompt.Builder(this)
                    .setTitle("Unlock Account Ledger")
                    .setSubtitle("Touch the fingerprint sensor")
                    .setConfirmationRequired(false)
                    .setNegativeButton("Use PIN", getMainExecutor(), (d, w) -> bioResult(false, ""));
            if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK);
            b.build().authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { bioResult(true, ""); }
                @Override public void onAuthenticationError(int code, CharSequence msg) {
                    boolean quiet = code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED || code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED;
                    bioResult(false, quiet ? "" : String.valueOf(msg));
                }
            });
        } catch (Exception e) {
            bioResult(false, "Couldn't start fingerprint: " + e.getMessage());
        }
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.koshBack && window.koshBack()", value -> {
            if (!"true".equals(value)) MainActivity.super.onBackPressed();
        });
    }

    class Bridge {
        @JavascriptInterface
        public String appVersion() {
            try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
        }

        @JavascriptInterface
        public String biometricStatus() {
            if (Build.VERSION.SDK_INT < 29) return "old_android";
            try {
                BiometricManager bm = getSystemService(BiometricManager.class);
                if (bm == null) return "no_hardware";
                int r = Build.VERSION.SDK_INT >= 30
                        ? bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                        : bm.canAuthenticate();
                if (r == BiometricManager.BIOMETRIC_SUCCESS) return "ok";
                if (r == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED) return "none_enrolled";
                if (r == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE) return "no_hardware";
                return "unavailable";
            } catch (Exception e) { return "unavailable"; }
        }

        @JavascriptInterface
        public boolean canUseBiometric() { return "ok".equals(biometricStatus()); }

        @JavascriptInterface
        public void authenticate() {
            runOnUiThread(() -> showPrompt(0));
        }

        @JavascriptInterface
        public void reload() {
            runOnUiThread(MainActivity.this::showLatest);
        }

        @JavascriptInterface
        public void saveBackup(String name, String text) {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 29) {
                    try {
                        ContentValues cv = new ContentValues();
                        cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                        cv.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                        cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                        Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                        if (uri != null) {
                            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                                os.write(text.getBytes(StandardCharsets.UTF_8));
                            }
                            Toast.makeText(MainActivity.this, "Backup saved to Downloads/" + name, Toast.LENGTH_LONG).show();
                        }
                    } catch (Exception ignored) { }
                }
                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("text/plain");
                share.putExtra(Intent.EXTRA_SUBJECT, name);
                share.putExtra(Intent.EXTRA_TEXT, text);
                startActivity(Intent.createChooser(share, "Save or share backup"));
            });
        }
    }
}

package app.waqti.amana;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.webkit.RenderProcessGoneDetail;
import android.content.Intent;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.Base64;
import android.widget.Toast;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.ValueCallback;

import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int REQ_ADHAN = 11;
    private static final int REQ_VAULT_FILE = 12;
    private static final int REQ_SAVE_VAULT = 13;
    private static final long MIN_SPLASH_MS = 5000L;

    private ValueCallback<Uri[]> vaultFileCallback;
    private WebView web;
    private FrameLayout root;
    private View splashView;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private long splashStartedAt;
    private boolean pageLoaded = false;
    private boolean splashDismissStarted = false;
    private boolean notificationPermissionRequested = false;
    private volatile String pendingAction = "";
    private byte[] pendingVaultBytes;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        splashStartedAt = SystemClock.elapsedRealtime();

        String act = cleanAction(getIntent());
        if (!act.isEmpty()) {
            pendingAction = act;
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }

        getWindow().setStatusBarColor(Color.rgb(9, 42, 47));
        getWindow().setNavigationBarColor(Color.rgb(9, 42, 47));

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(9, 42, 47));

        web = new WebView(this);
        web.setVisibility(View.INVISIBLE);
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        splashView = createSplashScreen();
        root.addView(splashView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                pageLoaded = true;
                maybeDismissSplash();
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                // Without this, a WebView renderer crash kills the whole app.
                recreate();
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback,
                    FileChooserParams fileChooserParams) {
                if (vaultFileCallback != null) {
                    vaultFileCallback.onReceiveValue(null);
                }
                vaultFileCallback = callback;
                try {
                    Intent picker = fileChooserParams.createIntent();
                    startActivityForResult(picker, REQ_VAULT_FILE);
                    return true;
                } catch (Exception e) {
                    vaultFileCallback = null;
                    callback.onReceiveValue(null);
                    return false;
                }
            }
        });
        web.addJavascriptInterface(new Bridge(), "WaqtiNative");
        web.loadUrl("file:///android_asset/index.html");

        // The splash stays for at least five seconds, and longer if the page
        // has not finished loading (for example, on a slower phone).
        mainHandler.postDelayed(this::maybeDismissSplash, MIN_SPLASH_MS);

        AlarmScheduler.scheduleNext(this);
    }

    private View createSplashScreen() {
        FrameLayout screen = new FrameLayout(this);
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(8, 35, 42), Color.rgb(13, 86, 82), Color.rgb(10, 52, 58)});
        screen.setBackground(background);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(28), dp(24), dp(28), dp(24));

        FrameLayout logoFrame = new FrameLayout(this);
        GradientDrawable logoBg = new GradientDrawable();
        logoBg.setColor(Color.WHITE);
        logoBg.setCornerRadius(dp(30));
        logoBg.setStroke(dp(1), Color.argb(55, 255, 255, 255));
        logoFrame.setBackground(logoBg);
        logoFrame.setElevation(dp(10));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams logoParams = new FrameLayout.LayoutParams(dp(92), dp(92), Gravity.CENTER);
        logoFrame.addView(logo, logoParams);

        LinearLayout.LayoutParams logoFrameParams = new LinearLayout.LayoutParams(dp(124), dp(124));
        logoFrameParams.bottomMargin = dp(26);
        content.addView(logoFrame, logoFrameParams);

        TextView appName = new TextView(this);
        appName.setText("ساعة صفا");
        appName.setTextColor(Color.WHITE);
        appName.setTextSize(32);
        appName.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        appName.setGravity(Gravity.CENTER);
        content.addView(appName, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View divider = new View(this);
        GradientDrawable line = new GradientDrawable();
        line.setColor(Color.rgb(230, 190, 112));
        line.setCornerRadius(dp(2));
        divider.setBackground(line);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(dp(54), dp(3));
        dividerParams.topMargin = dp(17);
        dividerParams.bottomMargin = dp(20);
        content.addView(divider, dividerParams);

        TextView dua = new TextView(this);
        dua.setText("الرجاء الدعاء لوالدي بالرحمة والمغفرة");
        dua.setTextColor(Color.rgb(245, 246, 239));
        dua.setTextSize(17);
        dua.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        dua.setGravity(Gravity.CENTER);
        dua.setLineSpacing(dp(5), 1.0f);
        content.addView(dua, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView credit = new TextView(this);
        credit.setText("Created & Developed by Mohamed Wafeek");
        credit.setTextColor(Color.rgb(205, 220, 215));
        credit.setTextSize(13);
        credit.setGravity(Gravity.CENTER);
        credit.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams creditParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        creditParams.topMargin = dp(22);
        content.addView(credit, creditParams);

        FrameLayout.LayoutParams contentParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        screen.addView(content, contentParams);

        // A restrained entrance animation; content remains readable and still.
        content.setAlpha(0f);
        content.setTranslationY(dp(12));
        content.animate().alpha(1f).translationY(0f).setDuration(650)
                .setInterpolator(new DecelerateInterpolator()).start();

        return screen;
    }

    private void maybeDismissSplash() {
        if (splashDismissStarted || !pageLoaded || splashView == null) return;

        long elapsed = SystemClock.elapsedRealtime() - splashStartedAt;
        long remaining = MIN_SPLASH_MS - elapsed;
        if (remaining > 0) {
            mainHandler.postDelayed(this::maybeDismissSplash, remaining);
            return;
        }

        splashDismissStarted = true;
        splashView.animate().alpha(0f).setDuration(420)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    if (root != null && splashView != null) root.removeView(splashView);
                    splashView = null;
                    if (web != null) web.setVisibility(View.VISIBLE);
                    requestNotificationPermissionIfNeeded();
                }).start();
    }

    private void requestNotificationPermissionIfNeeded() {
        if (notificationPermissionRequested) return;
        notificationPermissionRequested = true;
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String act = cleanAction(intent);
        if (!act.isEmpty() && web != null) {
            if (!pageLoaded) pendingAction = act;
            else web.evaluateJavascript("window.onNativeLaunch&&window.onNativeLaunch('" + act + "')", null);
        }
    }

    private static String cleanAction(Intent in) {
        if (in == null) return "";
        String a = in.getStringExtra("action");
        if ("qiyam".equals(a) || "prayer".equals(a) || "timer".equals(a) || "nag".equals(a)) return a;
        return "";
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VAULT_FILE) {
            if (vaultFileCallback != null) {
                Uri[] results = null;
                if (resultCode == RESULT_OK && data != null) {
                    if (data.getClipData() != null) {
                        int count = data.getClipData().getItemCount();
                        results = new Uri[count];
                        for (int i = 0; i < count; i++) results[i] = data.getClipData().getItemAt(i).getUri();
                    } else if (data.getData() != null) {
                        results = new Uri[]{data.getData()};
                    }
                }
                vaultFileCallback.onReceiveValue(results);
                vaultFileCallback = null;
            }
            return;
        }
        if (requestCode == REQ_SAVE_VAULT) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null && pendingVaultBytes != null) {
                try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                    if (out != null) { out.write(pendingVaultBytes); Toast.makeText(this, "تم حفظ الملف في الهاتف ✓", Toast.LENGTH_LONG).show(); }
                } catch (Exception e) { Toast.makeText(this, "تعذر حفظ الملف", Toast.LENGTH_LONG).show(); }
            }
            pendingVaultBytes = null;
            return;
        }
        if (requestCode != REQ_ADHAN || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        String name = "adhan";
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) name = c.getString(idx);
            }
        } catch (Exception ignored) {
        }
        AlarmScheduler.prefs(this).edit()
                .putString("adhanUri", uri.toString())
                .putString("adhanName", name)
                .apply();
        web.evaluateJavascript(
                "window.onAdhanPicked&&window.onAdhanPicked(" + JSONObject.quote(name) + ")", null);
    }

    @Override
    public void onBackPressed() {
        moveTaskToBack(true);
    }

    /** Functions the page can call. */
    private class Bridge {
        @JavascriptInterface
        public void saveVaultFile(String name, String mime, String base64) {
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                String safeName = (name == null || name.trim().isEmpty()) ? "vault-file" : name;
                String type = (mime == null || mime.isEmpty()) ? "application/octet-stream" : mime;
                runOnUiThread(() -> {
                    try {
                        if (Build.VERSION.SDK_INT >= 29) {
                            ContentValues values = new ContentValues();
                            values.put(MediaStore.Downloads.DISPLAY_NAME, safeName);
                            values.put(MediaStore.Downloads.MIME_TYPE, type);
                            values.put(MediaStore.Downloads.IS_PENDING, 1);
                            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                            if (uri == null) throw new Exception("create failed");
                            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                                if (out == null) throw new Exception("open failed");
                                out.write(bytes);
                            }
                            ContentValues done = new ContentValues();
                            done.put(MediaStore.Downloads.IS_PENDING, 0);
                            getContentResolver().update(uri, done, null, null);
                            Toast.makeText(MainActivity.this, "تم حفظ الملف في مجلد التنزيلات ✓", Toast.LENGTH_LONG).show();
                        } else {
                            pendingVaultBytes = bytes;
                            Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                            create.addCategory(Intent.CATEGORY_OPENABLE);
                            create.setType(type);
                            create.putExtra(Intent.EXTRA_TITLE, safeName);
                            startActivityForResult(create, REQ_SAVE_VAULT);
                        }
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "تعذر حفظ الملف على الهاتف", Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "تعذر تجهيز الملف للتنزيل", Toast.LENGTH_LONG).show());
            }
        }

        /** Downloads a URL only when it resolves to an actual video file. */
        @JavascriptInterface
        public void downloadVideo(String rawUrl) {
            if (rawUrl == null || !(rawUrl.startsWith("https://") || rawUrl.startsWith("http://"))) {
                notifyVideoDownload(false, "الرابط غير صحيح.");
                return;
            }
            new Thread(() -> {
                HttpURLConnection connection = null;
                try {
                    URL url = new URL(rawUrl);
                    connection = (HttpURLConnection) url.openConnection();
                    connection.setInstanceFollowRedirects(true);
                    connection.setRequestMethod("HEAD");
                    connection.setConnectTimeout(12000);
                    connection.setReadTimeout(12000);
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
                    int code = connection.getResponseCode();
                    String type = connection.getContentType();
                    String disposition = connection.getHeaderField("Content-Disposition");
                    String finalUrl = connection.getURL().toString();
                    if (code < 200 || code >= 400) {
                        notifyVideoDownload(false, "الموقع رفض فحص الرابط أو الرابط غير متاح.");
                        return;
                    }
                    String path = Uri.parse(finalUrl).getLastPathSegment();
                    boolean videoType = type != null && type.toLowerCase().startsWith("video/");
                    boolean videoName = path != null && path.toLowerCase().matches(".*\\.(mp4|m4v|mov|webm|3gp|mkv)(\\?.*)?$");
                    if (!videoType && !videoName) {
                        notifyVideoDownload(false, "الرابط يفتح صفحة أو ملفًا غير معروف، وليس ملف فيديو مباشرًا قابلًا للتنزيل. جرّب رابط تنزيل الفيديو الأصلي إن كان متاحًا من المنصة.");
                        return;
                    }
                    String fileName = path;
                    if (disposition != null && disposition.toLowerCase().contains("filename=")) {
                        int at = disposition.toLowerCase().indexOf("filename=");
                        fileName = disposition.substring(at + 9).replace("\"", "").replace("'", "").trim();
                    }
                    if (fileName == null || fileName.trim().isEmpty()) fileName = "video-" + System.currentTimeMillis() + ".mp4";
                    fileName = fileName.replaceAll("[\\\\/:*?\\\"<>|]", "_");
                    final String name = fileName;
                    final String mime = (type == null || !type.toLowerCase().startsWith("video/")) ? "video/mp4" : type;
                    runOnUiThread(() -> {
                        try {
                            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(finalUrl));
                            request.setTitle(name);
                            request.setDescription("تنزيل الفيديو من ساعة صفا");
                            request.setMimeType(mime);
                            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
                            request.addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
                            manager.enqueue(request);
                            notifyVideoDownload(true, "بدأ تنزيل الفيديو. هتلاقيه في مجلد التنزيلات، وهيظهر إشعار عند اكتماله.");
                        } catch (Exception ex) {
                            notifyVideoDownload(false, "تعذر بدء التنزيل على الهاتف.");
                        }
                    });
                } catch (Exception ex) {
                    notifyVideoDownload(false, "تعذر الوصول للرابط. تأكد أنه متاح وحاول مرة أخرى.");
                } finally {
                    if (connection != null) connection.disconnect();
                }
            }).start();
        }

        private void notifyVideoDownload(boolean ok, String message) {
            runOnUiThread(() -> {
                if (web != null) web.evaluateJavascript("window.onVideoDownloadResult&&window.onVideoDownloadResult("
                        + ok + "," + JSONObject.quote(message) + ")", null);
            });
        }

        @JavascriptInterface
        public void setAlarms(String json) {
            try {
                JSONObject o = new JSONObject(json);
                SharedPreferences.Editor e = AlarmScheduler.prefs(MainActivity.this).edit();
                e.putString("tone", o.optString("tone", "chime")).apply();
                AlarmScheduler.save(MainActivity.this, json);
            } catch (Exception ignored) {
            }
        }

        /** Chooses one of the bundled muezzin recordings (empty path = none). */
        @JavascriptInterface
        public void setAdhanAsset(String path, String name) {
            try {
                AlarmScheduler.prefs(MainActivity.this).edit()
                        .putString("adhanAsset", path == null ? "" : path)
                        .putString("adhanAssetName", name == null ? "" : name)
                        .apply();
            } catch (Exception ignored) {
            }
        }

        @JavascriptInterface
        public String getLaunchAction() {
            String a = pendingAction;
            pendingAction = "";
            return a;
        }

        @JavascriptInterface
        public String getAdhanName() {
            return AlarmScheduler.prefs(MainActivity.this).getString("adhanName", "");
        }

        @JavascriptInterface
        public void pickAdhan() {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("audio/*");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                startActivityForResult(i, REQ_ADHAN);
            });
        }

        @JavascriptInterface
        public void test() {
            // Second press stops the sound instead of starting it again.
            if (AlarmService.running) {
                stopService(new Intent(MainActivity.this, AlarmService.class));
                return;
            }
            Intent s = new Intent(MainActivity.this, AlarmService.class);
            s.putExtra("kind", "prayer");
            s.putExtra("title", "تنبيه تجريبي");
            s.putExtra("text", "هكذا سيبدو تنبيه الصلاة");
            startForegroundService(s);
        }

        @JavascriptInterface
        public void stopAlarm() {
            try {
                Intent s = new Intent(MainActivity.this, AlarmService.class);
                s.setAction(AlarmService.ACTION_STOP);
                startService(s);
            } catch (Exception ignored) {
            }
        }

        @JavascriptInterface
        public void openUrl(String u) {
            if (u == null || !(u.startsWith("http://") || u.startsWith("https://"))) return;
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
                } catch (Exception ignored) {
                }
            });
        }

        @JavascriptInterface
        public void keepScreen(boolean on) {
            runOnUiThread(() -> web.setKeepScreenOn(on));
        }
    }
}

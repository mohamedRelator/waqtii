package app.waqti.amana;

import android.Manifest;
import android.app.Activity;
import android.webkit.RenderProcessGoneDetail;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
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
    private ValueCallback<Uri[]> vaultFileCallback;
    private WebView web;
    private volatile String pendingAction = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String act = cleanAction(getIntent());
        if (!act.isEmpty()) {
            pendingAction = act;
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }

        web = new WebView(this);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        web.setWebViewClient(new WebViewClient() {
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

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }

        AlarmScheduler.scheduleNext(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String act = cleanAction(intent);
        if (!act.isEmpty() && web != null) {
            web.evaluateJavascript("window.onNativeLaunch&&window.onNativeLaunch('" + act + "')", null);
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

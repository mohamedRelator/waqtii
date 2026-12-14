package app.dare.timer;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebChromeClient;
import android.webkit.ValueCallback;
import android.net.Uri;
import android.webkit.WebView;
import java.util.Locale;

public class MainActivity extends Activity {
    WebView web;
    TextToSpeech tts;
    boolean ttsReady = false;
    ValueCallback<Uri[]> fileCb;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.parseColor("#0a0a0f"));
        getWindow().setNavigationBarColor(Color.parseColor("#0a0a0f"));
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0a0a0f"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS) {
                    try { tts.setLanguage(new Locale("ar", "EG")); } catch (Exception e) { }
                    ttsReady = true;
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) { try { fileCb.onReceiveValue(null); } catch (Exception e) { } }
                fileCb = cb;
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("audio/*");
                    startActivityForResult(Intent.createChooser(i, "اختار أغنية"), 77);
                } catch (Exception e) { fileCb = null; return false; }
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "NAT");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override protected void onActivityResult(int rc, int res, Intent d) {
        super.onActivityResult(rc, res, d);
        if (rc == 77 && fileCb != null) {
            Uri[] r = null;
            if (res == RESULT_OK && d != null && d.getData() != null) r = new Uri[]{d.getData()};
            fileCb.onReceiveValue(r);
            fileCb = null;
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.evaluateJavascript("window.__resume&&window.__resume()", null);
    }

    boolean locked = false;

    boolean immersive = true;

    void applyBars() {
        try {
            if (locked && immersive) {
                getWindow().getDecorView().setSystemUiVisibility(
                    android.view.View.SYSTEM_UI_FLAG_FULLSCREEN | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            } else {
                getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_VISIBLE);
            }
        } catch (Exception e) { }
    }

    void applyLock(boolean on) {
        if (on == locked) return;
        locked = on;
        applyBars();
    }

    @Override protected void onDestroy() {
        try { if (tts != null) { tts.stop(); tts.shutdown(); } } catch (Exception e) { }
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (locked) return;
        super.onBackPressed();
    }

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) applyBars();
    }

    // speaks the sentence in short phrases with small pauses and a slightly falling tone, so it sounds like a person talking to himself
    void sayNatural(String text, float pitch, float rate, String voiceName) {
        if (tts == null || !ttsReady) return;
        try {
            int r = tts.setLanguage(new Locale("ar", "EG"));
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                r = tts.setLanguage(new Locale("ar"));
            }
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) return;
            if (voiceName != null && voiceName.length() > 0) {
                for (Voice v : tts.getVoices()) {
                    if (v.getName().equals(voiceName)) { tts.setVoice(v); break; }
                }
            }
            java.util.ArrayList<String> parts = new java.util.ArrayList<String>();
            java.util.ArrayList<String> ends = new java.util.ArrayList<String>();
            StringBuilder cur = new StringBuilder();
            int n = text.length();
            for (int i = 0; i < n; i++) {
                char c = text.charAt(i);
                if (c == '.' || c == '\u2026' || c == '\u060C' || c == '\u061F' || c == '?' || c == '!') {
                    int j2 = i;
                    while (j2 + 1 < n && text.charAt(j2 + 1) == '.') j2++;
                    String end = (j2 > i || c == '\u2026') ? "..." : String.valueOf(c);
                    i = j2;
                    String p = cur.toString().trim();
                    if (p.length() > 0) { parts.add(p); ends.add(end); }
                    cur.setLength(0);
                } else {
                    cur.append(c);
                }
            }
            String tail = cur.toString().trim();
            if (tail.length() > 0) { parts.add(tail); ends.add("."); }
            if (parts.isEmpty()) return;
            java.util.Random rnd = new java.util.Random();
            for (int i = 0; i < parts.size(); i++) {
                String e = ends.get(i);
                boolean last = (i == parts.size() - 1);
                float p = pitch * (1f + (rnd.nextFloat() - 0.5f) * 0.06f);
                float sp = rate * (1f + (rnd.nextFloat() - 0.5f) * 0.06f);
                if (last && !(e.equals("\u061F") || e.equals("?"))) p *= 0.95f;
                if (e.equals("\u061F") || e.equals("?")) p *= 1.07f;
                if (e.equals("...")) sp *= 0.88f;
                if (e.equals("!")) { p *= 1.05f; sp *= 1.05f; }
                tts.setPitch(p);
                tts.setSpeechRate(sp);
                tts.speak(parts.get(i), i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, "dare" + i);
                if (!last) {
                    long pause = e.equals("...") ? 420 : (e.equals("\u060C") ? 160 : 260);
                    tts.playSilentUtterance(pause, TextToSpeech.QUEUE_ADD, "dsil" + i);
                }
            }
        } catch (Exception e) { }
    }

    class Bridge {
        @JavascriptInterface public void setAlarm(long at, String title) {
            AlarmReceiver.schedule(MainActivity.this, at, title);
        }
        @JavascriptInterface public void cancelAlarm() {
            AlarmReceiver.cancel(MainActivity.this);
        }
        @JavascriptInterface public void setLocked(final boolean on) {
            runOnUiThread(new Runnable() { public void run() { applyLock(on); } });
        }
        @JavascriptInterface public void stopAlert() {
            AlarmReceiver.stopAlert(MainActivity.this);
        }
        @JavascriptInterface public void speak(final String text, final float pitch, final float rate) {
            runOnUiThread(new Runnable() { public void run() {
                if (tts != null && ttsReady) {
                    try {
                        int r = tts.setLanguage(new Locale("ar", "EG"));
                        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                            r = tts.setLanguage(new Locale("ar"));
                        }
                        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                            return;
                        }
                        tts.setPitch(pitch);
                        tts.setSpeechRate(rate);
                        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dare");
                    } catch (Exception e) { }
                }
            } });
        }
        @JavascriptInterface public void setFull(final boolean on) {
            runOnUiThread(new Runnable() { public void run() { immersive = on; applyBars(); } });
        }
        @JavascriptInterface public String voices() {
            StringBuilder sb = new StringBuilder("[");
            try {
                if (tts != null && ttsReady) {
                    boolean first = true;
                    for (Voice v : tts.getVoices()) {
                        if (!"ar".equals(v.getLocale().getLanguage())) continue;
                        if (!first) sb.append(",");
                        first = false;
                        sb.append("{\"n\":\"").append(v.getName()).append("\",\"l\":\"").append(v.getLocale().toString())
                          .append("\",\"q\":").append(v.getQuality()).append(",\"net\":").append(v.isNetworkConnectionRequired()).append("}");
                    }
                }
            } catch (Exception e) { }
            sb.append("]");
            return sb.toString();
        }
        @JavascriptInterface public void say(final String text, final float pitch, final float rate, final String voiceName) {
            runOnUiThread(new Runnable() { public void run() { sayNatural(text, pitch, rate, voiceName); } });
        }
        @JavascriptInterface public void stopSpeak() {
            runOnUiThread(new Runnable() { public void run() {
                try { if (tts != null) tts.stop(); } catch (Exception e) { }
            } });
        }
    }
}

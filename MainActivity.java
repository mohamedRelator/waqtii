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
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import java.util.Locale;

public class MainActivity extends Activity {
    WebView web;
    TextToSpeech tts;
    boolean ttsReady = false;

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
        web.addJavascriptInterface(new Bridge(), "NAT");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.evaluateJavascript("window.__resume&&window.__resume()", null);
    }

    boolean locked = false;

    void applyLock(boolean on) {
        if (on == locked) return;
        locked = on;
        try {
            if (on) {
                getWindow().getDecorView().setSystemUiVisibility(
                    android.view.View.SYSTEM_UI_FLAG_FULLSCREEN | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            } else {
                getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_VISIBLE);
            }
        } catch (Exception e) { }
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
        if (f && locked) {
            getWindow().getDecorView().setSystemUiVisibility(
                android.view.View.SYSTEM_UI_FLAG_FULLSCREEN | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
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
        @JavascriptInterface public void stopSpeak() {
            runOnUiThread(new Runnable() { public void run() {
                try { if (tts != null) tts.stop(); } catch (Exception e) { }
            } });
        }
    }
}

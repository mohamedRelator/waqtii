package app.waqti.amana;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.View;
import android.widget.RemoteViews;

/** Plays the alarm sound (the chosen adhan file, or the phone's alarm tone) and shows the notification. */
public class AlarmService extends Service {
    static final String CHANNEL = "waqti_alarm_red_v2";
    static final String HABIT_CHANNEL = "waqti_challenge_reminders_v2";
    private static final int HABIT_NOTIF_ID = 78;
    static final String ACTION_STOP = "app.waqti.amana.STOP";
    private static final int NOTIF_ID = 77;
    static volatile boolean running = false;

    private MediaPlayer player;
    private String currentTone = "chime";
    private String currentAsset = "";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable killer = this::finishAlarm;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            // Must still be a foreground service when started with startForegroundService.
            finishAlarm();
            return START_NOT_STICKY;
        }

        String kind = intent != null ? intent.getStringExtra("kind") : null;
        currentTone = intent != null ? intent.getStringExtra("tone") : "chime";
        currentAsset = intent != null ? intent.getStringExtra("adhanAsset") : "";
        String title = intent != null ? intent.getStringExtra("title") : null;
        String text = intent != null ? intent.getStringExtra("text") : null;
        if (kind == null) kind = "prayer";
        if (title == null || title.isEmpty()) title = "Razman";
        if (text == null) text = "";

        createChannel();
        boolean habitReminder = "habit".equals(kind);
        int notificationId = habitReminder ? HABIT_NOTIF_ID : NOTIF_ID;
        String notificationChannel = habitReminder ? HABIT_CHANNEL : CHANNEL;

        Intent open = new Intent(this, MainActivity.class);
        open.putExtra("action", kind);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(
                this, 1, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stop = new Intent(this, AlarmService.class);
        stop.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getForegroundService(
                this, 2, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        RemoteViews small = new RemoteViews(getPackageName(), R.layout.notif_small);
        RemoteViews big = new RemoteViews(getPackageName(), R.layout.notif_big);
        for (RemoteViews rv : new RemoteViews[]{small, big}) {
            rv.setTextViewText(R.id.n_title, title);
            rv.setTextViewText(R.id.n_text, text);
            if (habitReminder) rv.setViewVisibility(R.id.n_stop, View.GONE);
            else rv.setOnClickPendingIntent(R.id.n_stop, stopPi);
        }

        Notification.Builder builder = new Notification.Builder(this, notificationChannel)
                .setSmallIcon(R.drawable.ic_stat)
                .setLargeIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setCustomContentView(small)
                .setCustomBigContentView(big)
                .setSubText(habitReminder ? "Razman · تحديات" : "Razman · تذكير")
                .setCategory(habitReminder ? Notification.CATEGORY_REMINDER : Notification.CATEGORY_ALARM)
                .setPriority(habitReminder ? Notification.PRIORITY_DEFAULT : Notification.PRIORITY_MAX)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(0xFF1B8A3A)
                .setColorized(true)
                .setShowWhen(true)
                .setContentIntent(openPi)
                .setOngoing(!habitReminder)
                .setAutoCancel(habitReminder);
        Notification n = builder.build();

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(notificationId, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(notificationId, n);
        }

        if (habitReminder) {
            // Briefly promote the reminder to a foreground notification, then leave it
            // as a normal dismissible notification without playing an alarm sound.
            handler.postDelayed(() -> {
                stopForeground(STOP_FOREGROUND_REMOVE);
                NotificationManager manager = getSystemService(NotificationManager.class);
                if (manager != null) manager.notify(HABIT_NOTIF_ID, n);
                stopSelf();
            }, 1000L);
            return START_NOT_STICKY;
        }

        play(kind);
        running = true;
        return START_NOT_STICKY;
    }

    private void play(String kind) {
        releasePlayer();
        SharedPreferences p = AlarmScheduler.prefs(this);
        String suffix = ("task".equals(kind) || "timer".equals(kind) || "habit".equals(kind)) ? "task" : ("nag".equals(kind) ? "nag" : ("qiyam".equals(kind) ? "qiyam" : "prayer"));
        String tone = currentTone == null ? "chime" : currentTone;
        String adhanUri = p.getString("adhanUri_" + suffix, "prayer".equals(suffix) ? p.getString("adhanUri", null) : null);
        String asset = currentAsset == null ? ("prayer".equals(suffix) ? p.getString("adhanAsset", "") : "") : currentAsset;
        boolean haveAsset = !asset.isEmpty();
        boolean useAdhan = ("adhan".equals(tone) || "task".equals(suffix)) && (haveAsset || adhanUri != null);

        boolean started = false;
        if (useAdhan) {
            if (haveAsset) started = startAsset(asset);
            if (!started && adhanUri != null) started = start(Uri.parse(adhanUri), false);
        }
        if (!started) {
            useAdhan = false;
            started = start(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), true);
        }
        handler.removeCallbacks(killer);
        handler.postDelayed(killer, useAdhan ? 6 * 60_000L : 90_000L);
    }

    private boolean start(Uri uri, boolean loop) {
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            mp.setDataSource(this, uri);
            mp.setLooping(loop);
            mp.setOnCompletionListener(m -> finishAlarm());
            mp.prepare();
            mp.start();
            player = mp;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Plays one of the muezzin recordings bundled in the app's assets. */
    private boolean startAsset(String path) {
        try {
            android.content.res.AssetFileDescriptor afd = getAssets().openFd(path);
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            mp.setLooping(false);
            mp.setOnCompletionListener(m -> finishAlarm());
            mp.prepare();
            mp.start();
            player = mp;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void releasePlayer() {
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) {
            }
            player.release();
            player = null;
        }
    }

    private void finishAlarm() {
        running = false;
        handler.removeCallbacks(killer);
        releasePlayer();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void createChannel() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, "تنبيهات الصلاة والقيام", NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setVibrationPattern(new long[]{0});
            ch.setBypassDnd(false);
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(HABIT_CHANNEL) == null) {
            NotificationChannel habit = new NotificationChannel(
                    HABIT_CHANNEL, "تذكيرات التحديات", NotificationManager.IMPORTANCE_DEFAULT);
            habit.setSound(null, null);
            habit.enableVibration(false);
            habit.setVibrationPattern(new long[]{0});
            nm.createNotificationChannel(habit);
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacks(killer);
        releasePlayer();
        super.onDestroy();
    }
}

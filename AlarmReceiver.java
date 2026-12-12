package app.dare.timer;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

public class AlarmReceiver extends BroadcastReceiver {
    static final String CH = "dare_done";
    static final int ID = 77;
    static final String PREF = "dare", K_AT = "at", K_TITLE = "title";

    static PendingIntent pi(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class);
        return PendingIntent.getBroadcast(c, 1, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void schedule(Context c, long at, String title) {
        SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        sp.edit().putLong(K_AT, at).putString(K_TITLE, title == null ? "" : title).apply();
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        Intent open = new Intent(c, MainActivity.class);
        PendingIntent show = PendingIntent.getActivity(c, 2, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, show), pi(c));
    }

    static void cancel(Context c) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply();
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pi(c));
        stopAlert(c);
    }

    static void stopAlert(Context c) {
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(ID);
    }

    @Override public void onReceive(Context c, Intent in) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().remove(K_AT).apply();
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        Uri snd = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "انتهاء التحدي", NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(snd, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            ch.enableVibration(true);
            ch.setVibrationPattern(new long[]{0, 600, 400, 600, 400, 600});
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent show = PendingIntent.getActivity(c, 3, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String t = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(K_TITLE, "");
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
        nb.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
          .setContentTitle("🔥 خلصت المدة. إنت دكر فعلاً!")
          .setContentText(t.isEmpty() ? "افتح التطبيق" : t)
          .setContentIntent(show)
          .setFullScreenIntent(show, true)
          .setCategory(Notification.CATEGORY_ALARM)
          .setAutoCancel(true);
        if (Build.VERSION.SDK_INT < 26) { nb.setSound(snd); nb.setVibrate(new long[]{0, 600, 400, 600}); nb.setPriority(Notification.PRIORITY_MAX); }
        Notification n = nb.build();
        n.flags |= Notification.FLAG_INSISTENT;
        nm.notify(ID, n);
    }
}

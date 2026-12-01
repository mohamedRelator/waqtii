package app.waqti.amana;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Keeps the list of upcoming alarms (sent by the page for the next 30 days) and always keeps
 * exactly one system alarm armed for the next one. When it fires, the receiver arms the next.
 */
public final class AlarmScheduler {
    private static final String PREFS = "waqti";
    private static final int REQ_ALARM = 100;

    private AlarmScheduler() {}

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void save(Context c, String json) {
        prefs(c).edit().putString("alarms", json).apply();
        scheduleNext(c);
    }

    public static void scheduleNext(Context c) {
        try {
            scheduleNextUnsafe(c);
        } catch (Throwable t) {
            // Never let scheduling problems crash the app or a receiver.
            android.util.Log.e("Waqti", "scheduleNext failed", t);
        }
    }

    private static void scheduleNextUnsafe(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        long now = System.currentTimeMillis();
        long bestAt = Long.MAX_VALUE;
        String kind = "prayer", title = "", text = "", tone = "chime", asset = "";
        try {
            String raw = prefs(c).getString("alarms", null);
            if (raw != null) {
                JSONArray arr = new JSONObject(raw).optJSONArray("alarms");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        long at = o.getLong("at");
                        if (at > now + 1000 && at < bestAt) {
                            bestAt = at;
                            kind = o.optString("kind", "prayer");
                            title = o.optString("title", "");
                            text = o.optString("text", "");
                            tone = o.optString("tone", "chime");
                            asset = o.optString("adhanAsset", "");
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }

        Intent i = new Intent(c, AlarmReceiver.class);
        i.setAction("app.waqti.amana.ALARM");
        i.putExtra("kind", kind);
        i.putExtra("title", title);
        i.putExtra("text", text);
        i.putExtra("tone", tone);
        i.putExtra("adhanAsset", asset);
        PendingIntent pi = PendingIntent.getBroadcast(
                c, REQ_ALARM, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        if (bestAt == Long.MAX_VALUE) {
            am.cancel(pi);
            return;
        }

        PendingIntent show = PendingIntent.getActivity(
                c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        // setAlarmClock fires exactly, even in Doze, and needs no special permission.
        try {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(bestAt, show), pi);
        } catch (SecurityException e) {
            // Exact alarms not allowed on this device: fall back to the closest inexact alarm.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, bestAt, pi);
        }
    }
}

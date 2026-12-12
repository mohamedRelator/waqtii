package app.dare.timer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent in) {
        SharedPreferences sp = c.getSharedPreferences(AlarmReceiver.PREF, Context.MODE_PRIVATE);
        long at = sp.getLong(AlarmReceiver.K_AT, 0);
        if (at > System.currentTimeMillis()) AlarmReceiver.schedule(c, at, sp.getString(AlarmReceiver.K_TITLE, ""));
    }
}

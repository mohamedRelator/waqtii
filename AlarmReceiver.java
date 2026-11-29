package app.waqti.amana;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Intent s = new Intent(context, AlarmService.class);
        s.putExtras(intent);
        try {
            context.startForegroundService(s);
        } catch (Exception ignored) {
        }
        AlarmScheduler.scheduleNext(context);
    }
}

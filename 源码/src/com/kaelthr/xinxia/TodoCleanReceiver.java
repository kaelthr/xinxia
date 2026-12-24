package com.kaelthr.xinxia;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public class TodoCleanReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        NotificationStore store = new NotificationStore(context);
        try {
            int hours = CleanupRules.hours(context);
            store.purgeExpiredTrash(TrashRules.days(context));
            store.cleanupCompletedTodos(hours);
            store.cleanupOldNotifications(hours);
        } finally {
            store.close();
        }
        if (AlarmScheduler.ACTION_CLEAN_TODOS.equals(action)) {
            AlarmScheduler.scheduleNextMidnight(context);
        } else {
            AlarmScheduler.scheduleNextHour(context);
        }
        Intent refresh = new Intent(XinxiaListenerService.ACTION_REFRESH).setPackage(context.getPackageName());
        context.sendBroadcast(refresh);
    }
}

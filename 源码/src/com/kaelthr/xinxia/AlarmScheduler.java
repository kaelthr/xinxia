package com.kaelthr.xinxia;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

public class AlarmScheduler {
    public static final String ACTION_CLEAN_TODOS = "com.kaelthr.xinxia.CLEAN_TODOS";
    public static final String ACTION_CLEAN_NOTIFICATIONS = "com.kaelthr.xinxia.CLEAN_NOTIFICATIONS";
    private static final int REQUEST_MIDNIGHT = 1001;
    private static final int REQUEST_HOURLY = 1002;

    public static void scheduleNextMidnight(Context context) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        cal.add(Calendar.DAY_OF_YEAR, 1);
        schedule(context, REQUEST_MIDNIGHT, ACTION_CLEAN_TODOS, cal.getTimeInMillis());
    }

    public static void scheduleNextHour(Context context) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        cal.add(Calendar.HOUR_OF_DAY, 1);
        schedule(context, REQUEST_HOURLY, ACTION_CLEAN_NOTIFICATIONS, cal.getTimeInMillis());
    }

    private static void schedule(Context context, int requestCode, String action, long triggerAt) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(context, TodoCleanReceiver.class).setAction(action);
        PendingIntent pi = PendingIntent.getBroadcast(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        }
    }
}

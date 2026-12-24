package com.kaelthr.xinxia;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class TodoBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        AlarmScheduler.scheduleNextMidnight(context);
        AlarmScheduler.scheduleNextHour(context);
    }
}

package com.hltz.classreminder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机 / 应用更新后重新排闹钟 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        try {
            ReminderScheduler.scheduleAll(ctx);
        } catch (Exception ignored) { }
    }
}

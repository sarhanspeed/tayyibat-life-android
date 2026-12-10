package com.zizo.muslim;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import java.util.Calendar;

/**
 * One opt-out daily Hisn al-Muslim reminder (8:15 AM device-local).
 * Only a notification is shown; no background audio or microphone usage.
 * The next reminder is scheduled after each delivery and again on device boot.
 * Android may postpone an inexact reminder to protect battery life.
 */
public final class DailyReminderReceiver extends BroadcastReceiver {
    private static final String PREFS="daily_hisn_reminder";
    private static final String ENABLED="enabled";
    private static final int ALARM_ID=7301, NOTIF_ID=7302;

    private static PendingIntent pending(Context ctx){
        Intent i=new Intent(ctx,DailyReminderReceiver.class);
        i.setAction("com.zizo.muslim.DAILY_HISN");
        return PendingIntent.getBroadcast(ctx,ALARM_ID,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    public static void restore(Context ctx){
        boolean enabled=ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getBoolean(ENABLED,true);
        plan(ctx,enabled);
    }
    public static void plan(Context ctx,boolean enabled){
        ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putBoolean(ENABLED,enabled).apply();
        AlarmManager manager=(AlarmManager)ctx.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi=pending(ctx);
        manager.cancel(pi);
        if(!enabled)return;
        Calendar date=Calendar.getInstance();
        date.set(Calendar.HOUR_OF_DAY,8);
        date.set(Calendar.MINUTE,15);
        date.set(Calendar.SECOND,0);
        date.set(Calendar.MILLISECOND,0);
        if(date.getTimeInMillis()<=System.currentTimeMillis()+15000)date.add(Calendar.DATE,1);
        // Prefer exact wake-up at 8:15 when the user granted alarm permission.
        // Fall back to an idle-allowed inexact alarm if Android denies it.
        PrayerScheduler.setAlarm(ctx,manager,date.getTimeInMillis(),pi,true);
    }
    @Override public void onReceive(Context ctx,Intent incoming){
        boolean enabled=ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getBoolean(ENABLED,true);
        if(!enabled)return;
        plan(ctx,true);
        if(Build.VERSION.SDK_INT>=33 &&
          ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        PrayerScheduler.createChannels(ctx);
        Intent open=new Intent(ctx,RihlatMainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent click=PendingIntent.getActivity(ctx,NOTIF_ID,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder notification=Build.VERSION.SDK_INT>=26
            ?new Notification.Builder(ctx,PrayerScheduler.CH_DHIKR)
            :new Notification.Builder(ctx);
        notification.setSmallIcon(android.R.drawable.ic_menu_today)
            .setContentTitle("🤲 حصن المسلم • أذكار الصباح")
            .setContentText("خصص دقائق لأذكار الصباح، وابحث عن طمأنينة يومك.")
            .setAutoCancel(true).setContentIntent(click).setCategory(Notification.CATEGORY_REMINDER);
        NotificationManager manager=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        manager.notify(NOTIF_ID,notification.build());
    }
}

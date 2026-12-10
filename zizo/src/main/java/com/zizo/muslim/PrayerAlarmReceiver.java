package com.zizo.muslim;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.media.RingtoneManager;

/** Triggered by Android's AlarmManager even if the app UI/process is closed. */
public final class PrayerAlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context ctx,Intent intent) {
        if(intent==null)return;
        String key=intent.getStringExtra("prayer_key");
        if(!PrayerCompletionStore.isPrayerKey(key))return;
        String prayer=intent.getStringExtra("prayer");
        String mode=intent.getStringExtra("mode");
        String kind=intent.getStringExtra("kind");
        String city=intent.getStringExtra("city");
        String timezone=intent.getStringExtra("timezone");
        long when=intent.getLongExtra("scheduled_at",System.currentTimeMillis());
        if(prayer==null)prayer="الصلاة";
        if(mode==null||"off".equals(mode))return;
        PrayerScheduler.createChannels(ctx);
        boolean notificationsAllowed=Build.VERSION.SDK_INT<33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;

        if("before".equals(kind)){
            if(!notificationsAllowed)return;
            long minutesUntil=Math.max(0,(when-System.currentTimeMillis()+30000L)/60000L);
            String title=minutesUntil>=58?"باقي ساعة على أذان "+prayer
                         :"باقي حوالي "+minutesUntil+" دقيقة على أذان "+prayer;
            plain(ctx,AdhanAlertManager.notificationId(key)+300,
                PrayerScheduler.CH_PRE,title,"استعد للصلاة واذكر الله • رحلة المسلم",false);
            return;
        }
        if(!"prayer".equals(kind))return;
        if("adhan".equals(mode)){
            // The alarm may start this foreground media playback service from
            // Doze. Do NOT gate playback on POST_NOTIFICATIONS; that permission
            // controls the notification drawer, not the user's sound selection.
            Intent play=new Intent(ctx,AdhanService.class);
            play.setAction(AdhanService.ACTION_PLAY);
            play.putExtra("prayer_key",key);
            play.putExtra("prayer",prayer);
            play.putExtra("scheduled_at",when);
            play.putExtra("city",city);
            play.putExtra("timezone",timezone);
            play.putExtra("preview",intent.getBooleanExtra("preview",false));
            play.putExtra("screen_test",intent.getBooleanExtra("screen_test",false));
            try{
                if(Build.VERSION.SDK_INT>=26)ctx.startForegroundService(play);
                else ctx.startService(play);
            }catch(Exception error){
                if(notificationsAllowed)
                    AdhanAlertManager.post(ctx,AdhanAlertManager.CHANNEL,key,prayer,when,city,timezone);
            }
            return;
        }
        if(!notificationsAllowed)return;
        // Tone and vibration notifications also open the same prayer-completion
        // screen via the user tap / authorized full-screen intent.
        String channel="tone".equals(mode)?PrayerScheduler.CH_TONE:PrayerScheduler.CH_VIBRATE;
        AdhanAlertManager.post(ctx,channel,key,prayer,when,city,timezone);
    }
    private static void plain(Context ctx,int id,String channel,String title,String details,boolean tone){
        Intent open=new Intent(ctx,RihlatMainActivity.class);
        PendingIntent click=PendingIntent.getActivity(ctx,id,open,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26
            ?new Notification.Builder(ctx,channel):new Notification.Builder(ctx);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title).setContentText(details).setContentIntent(click)
            .setAutoCancel(true).setCategory(Notification.CATEGORY_REMINDER);
        if(Build.VERSION.SDK_INT<26&&tone)
            b.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
        ((NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE)).notify(id,b.build());
    }
}

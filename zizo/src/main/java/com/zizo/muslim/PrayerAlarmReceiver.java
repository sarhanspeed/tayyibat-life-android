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

/** At prayer time play adhan/tone; exactly one hour before show reminder only. */
public final class PrayerAlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context ctx,Intent intent){
        String prayer=intent.getStringExtra("prayer");
        String mode=intent.getStringExtra("mode");
        String kind=intent.getStringExtra("kind");
        if(prayer==null)prayer="الصلاة";
        if(mode==null||mode.equals("off"))return;
        PrayerScheduler.createChannels(ctx);
        if(Build.VERSION.SDK_INT>=33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        int notificationId=500+Math.abs(prayer.hashCode()%75);
        if("before".equals(kind)){
            deliver(ctx,notificationId+100,prayer,PrayerScheduler.CH_PRE,
                "باقي ساعة على أذان "+prayer,
                "استعد للصلاة واذكر الله • رحلة المسلم",false);
            return;
        }
        if("adhan".equals(mode)){
            Intent play=new Intent(ctx,AdhanService.class);
            play.setAction(AdhanService.ACTION_PLAY);
            play.putExtra("prayer",prayer);
            try {
                if(Build.VERSION.SDK_INT>=26)ctx.startForegroundService(play);
                else ctx.startService(play);
            } catch(Exception error){
                deliver(ctx,notificationId,prayer,PrayerScheduler.CH_TONE,
                    "حان موعد صلاة "+prayer,"تعذر تشغيل الأذان؛ اضغط لفتح التطبيق",true);
            }
            return;
        }
        deliver(ctx,notificationId,prayer,
            "tone".equals(mode)?PrayerScheduler.CH_TONE:PrayerScheduler.CH_VIBRATE,
            "حان الآن موعد صلاة "+prayer,
            "حيّ على الصلاة • رحلة المسلم","tone".equals(mode));
    }
    private static void deliver(Context ctx,int id,String prayer,String channel,String title,String message,boolean tone){
        Intent launch=new Intent(ctx,RihlatMainActivity.class);
        PendingIntent open=PendingIntent.getActivity(ctx,id,launch,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder notification=Build.VERSION.SDK_INT>=26
            ?new Notification.Builder(ctx,channel):new Notification.Builder(ctx);
        notification.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title).setContentText(message)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true).setContentIntent(open);
        if(Build.VERSION.SDK_INT<26 && tone)
            notification.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
        ((NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE)).notify(id,notification.build());
    }
}

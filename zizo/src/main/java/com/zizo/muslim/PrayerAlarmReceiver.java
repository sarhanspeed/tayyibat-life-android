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
import android.os.PowerManager;
import android.media.RingtoneManager;
import android.media.AudioAttributes;
import android.net.Uri;

public class PrayerAlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context ctx,Intent intent){
        String prayer=intent.getStringExtra("prayer");
        String mode=intent.getStringExtra("mode");
        if(prayer==null)prayer="الصلاة";
        if(mode==null||"off".equals(mode))return;
        PrayerScheduler.createChannels(ctx);
        if(Build.VERSION.SDK_INT>=33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        final int nid=400+Math.abs(prayer.hashCode()%50);
        if("adhan".equals(mode)){
            Intent play=new Intent(ctx,AdhanService.class);play.setAction(AdhanService.ACTION_PLAY);play.putExtra("prayer",prayer);
            try{if(Build.VERSION.SDK_INT>=26)ctx.startForegroundService(play);else ctx.startService(play);}
            catch(Exception ex){notify(ctx,nid,prayer,"tone");}
            return;
        }
        notify(ctx,nid,prayer,mode);
    }
    static void notify(Context ctx,int id,String prayer,String mode){
        Intent launch=new Intent(ctx,RihlatMainActivity.class);
        PendingIntent open=PendingIntent.getActivity(ctx,id,launch,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        String ch="tone".equals(mode)?PrayerScheduler.CH_TONE:PrayerScheduler.CH_VIBRATE;
        Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(ctx,ch):new Notification.Builder(ctx);
        builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("حان الآن موعد صلاة "+prayer)
            .setContentText("حيّ على الصلاة • رحلة المسلم").setAutoCancel(true).setContentIntent(open).setCategory(Notification.CATEGORY_REMINDER);
        if(Build.VERSION.SDK_INT<26 && "tone".equals(mode))builder.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
        NotificationManager nm=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.notify(id,builder.build());
    }
}
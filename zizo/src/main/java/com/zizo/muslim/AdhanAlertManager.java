package com.zizo.muslim;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.net.Uri;

/** Authorized OS alarm notification, not a direct background activity launch. */
public final class AdhanAlertManager {
    public static final String EXTRA_KEY="prayer_key";
    public static final String EXTRA_PRAYER="prayer_name";
    public static final String EXTRA_WHEN="prayer_when";
    public static final String EXTRA_CITY="prayer_city";
    public static final String EXTRA_TIMEZONE="prayer_timezone";
    public static final String EXTRA_PREVIEW="preview";
    private static final String PREFS="rihlat_adhan_screen_v34";
    private static final String PREF_FULLSCREEN="enable_fullscreen_alarm";
    static final String CHANNEL="adhan_alarm_screen_v34";
    private AdhanAlertManager(){}

    public static int notificationId(String prayerKey){
        if(!PrayerCompletionStore.isPrayerKey(prayerKey))return 8500;
        for(int i=0;i<PrayerScheduler.KEYS.length;i++)
            if(PrayerScheduler.KEYS[i].equals(prayerKey))return 8500+i;
        return 8500;
    }
    public static boolean wantsFullScreen(Context ctx){
        return ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getBoolean(PREF_FULLSCREEN,true);
    }
    public static void setFullScreen(Context ctx,boolean enabled){
        ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putBoolean(PREF_FULLSCREEN,enabled).apply();
    }
    public static boolean permissionGranted(Context ctx){
        if(Build.VERSION.SDK_INT>=34){
            NotificationManager nm=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            return nm.canUseFullScreenIntent();
        }
        return true;
    }
    public static boolean willShowFullScreen(Context ctx){
        return wantsFullScreen(ctx)&&permissionGranted(ctx);
    }
    public static void openPermissionSettings(Context ctx) {
        Intent intent;
        if(Build.VERSION.SDK_INT>=34){
            intent=new Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT",
                Uri.parse("package:"+ctx.getPackageName()));
        }else{
            // ACTION_APPLICATION_DETAILS_SETTINGS exists since API 9; unlike
            // Settings.EXTRA_APP_PACKAGE it works on minSdk 24 devices.
            intent=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:"+ctx.getPackageName()));
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{ctx.startActivity(intent);}
        catch(Exception ignored){
            Intent fallback=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:"+ctx.getPackageName()));
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);ctx.startActivity(fallback);
        }
    }
    public static void createChannel(Context ctx){
        if(Build.VERSION.SDK_INT<26)return;
        NotificationManager nm=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel c=new NotificationChannel(CHANNEL,"واجهة الأذان والتنبيه عند الصلاة",NotificationManager.IMPORTANCE_HIGH);
        c.setDescription("تنبيه واضح للأذان؛ الصوت عبر خدمة أندرويد الأصلية");
        c.setSound(null,null);
        c.enableVibration(false);
        c.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(c);
    }
    public static PendingIntent screenIntent(Context ctx,String key,String prayer,long when,String city,String timezone,boolean preview){
        Intent i=new Intent(ctx,AdhanAlertActivity.class);
        i.setAction("com.zizo.muslim.OPEN_ADHAN_"+notificationId(key)+"_"+when+"_"+preview);
        i.putExtra(EXTRA_KEY,key);
        i.putExtra(EXTRA_PRAYER,prayer);
        i.putExtra(EXTRA_WHEN,when);
        i.putExtra(EXTRA_CITY,city);
        i.putExtra(EXTRA_TIMEZONE,timezone);
        i.putExtra(EXTRA_PREVIEW,preview);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx,notificationId(key),i,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    public static Notification build(
        Context ctx,String channel,String key,String prayer,long when,String city,String timezone,
        boolean foreground,PendingIntent stopAction,boolean preview,boolean triggerFullScreen) {
        createChannel(ctx);
        PendingIntent open=screenIntent(ctx,key,prayer,when,city,timezone,preview);
        Notification.Builder b=Build.VERSION.SDK_INT>=26
            ?new Notification.Builder(ctx,channel)
            :new Notification.Builder(ctx);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("🕌 حان أذان "+prayer)
            .setContentText((city==null?"رحلة المسلم":city)+" • اضغط لعرض الصلاة وتسجيل أدائها")
            .setContentIntent(open)
            .setWhen(when>0?when:System.currentTimeMillis())
            .setShowWhen(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(foreground)
            .setAutoCancel(!foreground);
        if(triggerFullScreen&&willShowFullScreen(ctx))b.setFullScreenIntent(open,true);
        if(stopAction!=null)
            b.addAction(new Notification.Action.Builder(
                android.R.drawable.ic_delete,"إيقاف صوت الأذان",stopAction).build());
        return b.build();
    }
    public static void post(Context ctx,String channel,String key,String prayer,long when,String city,String timezone) {
        post(ctx,channel,key,prayer,when,city,timezone,true);
    }
    public static void postQuiet(Context ctx,String channel,String key,String prayer,long when,String city,String timezone) {
        post(ctx,channel,key,prayer,when,city,timezone,false);
    }
    private static void post(Context ctx,String channel,String key,String prayer,long when,String city,
                             String timezone,boolean triggerFullScreen) {
        NotificationManager manager=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        manager.notify(notificationId(key),build(ctx,channel,key,prayer,when,city,timezone,false,null,false,triggerFullScreen));
    }
}

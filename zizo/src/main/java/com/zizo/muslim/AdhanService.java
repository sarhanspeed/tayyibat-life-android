package com.zizo.muslim;

import android.Manifest;
import android.app.Service;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.app.PendingIntent;

/**
 * Real foreground adhan alarm playback. The high-importance foreground alarm
 * notification can open AdhanAlertActivity through Android's full-screen intent
 * mechanism if the device/user grants it. Never calls startActivity() from background.
 */
public final class AdhanService extends Service {
    public static final String ACTION_PLAY="com.zizo.muslim.ADHAN_PLAY";
    public static final String ACTION_STOP="com.zizo.muslim.ADHAN_STOP";
    private static final int FOREGROUND_ID=6201;
    private MediaPlayer player;
    private String prayer,key,city,timezone;
    private long when;
    private boolean preview,screenTest,completed=false;

    public static void createChannel(android.content.Context ctx){
        AdhanAlertManager.createChannel(ctx);
    }
    @Override public void onCreate(){super.onCreate();createChannel(this);}
    private PendingIntent stopAction(){
        Intent stop=new Intent(this,AdhanService.class).setAction(ACTION_STOP);
        return PendingIntent.getService(this,6002,stop,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null)return START_NOT_STICKY;
        if(ACTION_STOP.equals(intent.getAction())){
            completed=false;stopSelf();return START_NOT_STICKY;
        }
        if(!ACTION_PLAY.equals(intent.getAction()))return START_NOT_STICKY;
        prayer=intent.getStringExtra("prayer");
        key=intent.getStringExtra("prayer_key");
        city=intent.getStringExtra("city");
        timezone=intent.getStringExtra("timezone");
        when=intent.getLongExtra("scheduled_at",System.currentTimeMillis());
        if(prayer==null)prayer="الصلاة";
        if(when<=0)when=System.currentTimeMillis();
        preview=intent.getBooleanExtra("preview",false)||!PrayerCompletionStore.isPrayerKey(key);
        screenTest=intent.getBooleanExtra("screen_test",false);
        completed=false;

        Notification foreground=AdhanAlertManager.build(
            this,AdhanAlertManager.CHANNEL,key,prayer,when,city,timezone,
            true,stopAction(),preview,!preview||screenTest);
        try{startForeground(FOREGROUND_ID,foreground);}
        catch(Exception ex){stopSelf();return START_NOT_STICKY;}
        releasePlayer();
        try{
            player=new MediaPlayer();
            player.setWakeMode(getApplicationContext(),android.os.PowerManager.PARTIAL_WAKE_LOCK);
            player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            String source=getSharedPreferences("rihlat_audio",MODE_PRIVATE).getString("adhan_source","adhan");
            String soundUri=getSharedPreferences("rihlat_audio",MODE_PRIVATE).getString("adhan_uri",null);
            if("custom".equals(source)&&soundUri!=null&&soundUri.startsWith("content://")){
                try{player.setDataSource(this,Uri.parse(soundUri));}
                catch(Exception e){usePackagedAdhan();}
            }else usePackagedAdhan();
            player.setOnPreparedListener(MediaPlayer::start);
            player.setOnCompletionListener(p->{
                completed=true;
                retainEventNotification();
                stopSelf();
            });
            player.setOnErrorListener((p,what,extra)->{
                retainEventNotification();
                stopSelf();return true;
            });
            player.prepareAsync();
        }catch(Exception e){
            retainEventNotification();
            stopSelf();
        }
        return START_NOT_STICKY;
    }
    private void usePackagedAdhan() throws Exception {
        try(AssetFileDescriptor audio=getResources().openRawResourceFd(R.raw.adhan)){
            if(audio==null)throw new Exception("Adhan resource missing");
            player.setDataSource(audio.getFileDescriptor(),audio.getStartOffset(),audio.getLength());
        }
    }
    private void retainEventNotification(){
        if(preview || !PrayerCompletionStore.isPrayerKey(key))return;
        if(Build.VERSION.SDK_INT>=33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        try{
            AdhanAlertManager.postQuiet(this,AdhanAlertManager.CHANNEL,key,prayer,when,city,timezone);
        }catch(Exception ignored){}
    }
    private void releasePlayer(){
        if(player!=null){
            try{player.reset();player.release();}catch(Exception ignored){}
            player=null;
        }
    }
    @Override public void onDestroy(){
        releasePlayer();super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}

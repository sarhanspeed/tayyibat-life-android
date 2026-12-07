package com.zizo.muslim;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.NotificationChannel;
import android.app.PendingIntent;
import android.content.Intent;
import android.media.MediaPlayer;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.IBinder;

public class AdhanService extends Service {
    public static final String ACTION_PLAY="com.zizo.muslim.ADHAN_PLAY";
    public static final String ACTION_STOP="com.zizo.muslim.ADHAN_STOP";
    private static final String CH="adhan_foreground_v2";
    private static final int ID=6201;
    private MediaPlayer player;
    public static void createChannel(android.content.Context context){
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel channel=new NotificationChannel(CH,"الأذان الكامل",NotificationManager.IMPORTANCE_LOW);
            channel.setSound(null,null);
            ((NotificationManager)context.getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        }
    }
    @Override public void onCreate(){super.onCreate();createChannel(this);}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null)return START_NOT_STICKY;
        if(ACTION_STOP.equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        String prayer=intent.getStringExtra("prayer");
        if(prayer==null)prayer="الصلاة";
        startForeground(ID,makeNotification(prayer));
        if(player!=null){player.release();player=null;}
        try{
            player=new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            String source=getSharedPreferences("rihlat_audio",MODE_PRIVATE).getString("adhan_source","adhan");
            String soundUri=getSharedPreferences("rihlat_audio",MODE_PRIVATE).getString("adhan_uri",null);
            boolean custom="custom".equals(source)&&soundUri!=null&&soundUri.startsWith("content://");
            if(custom){
                try {
                    player.setDataSource(this,android.net.Uri.parse(soundUri));
                }catch(Exception e){
                    android.content.res.AssetFileDescriptor audio=getResources().openRawResourceFd(R.raw.adhan);
                    player.setDataSource(audio.getFileDescriptor(),audio.getStartOffset(),audio.getLength());
                    audio.close();
                }
            }else{
                android.content.res.AssetFileDescriptor audio=getResources().openRawResourceFd(R.raw.adhan);
                player.setDataSource(audio.getFileDescriptor(),audio.getStartOffset(),audio.getLength());
                audio.close();
            }
            player.prepare();
            player.setOnCompletionListener(p->stopSelf());
            player.setOnErrorListener((p,what,extra)->{stopSelf();return true;});
            player.start();
        }catch(Exception e){stopSelf();}
        return START_NOT_STICKY;
    }
    private Notification makeNotification(String prayer){
        Intent open=new Intent(this,RihlatMainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(this,6001,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent stop=new Intent(this,AdhanService.class);stop.setAction(ACTION_STOP);
        PendingIntent stopPI=PendingIntent.getService(this,6002,stop,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CH):new Notification.Builder(this);
        return b.setContentTitle("حان الآن موعد "+prayer).setContentText("يُرفع الآن الأذان • رحلة المسلم")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(pi).setOngoing(true).setCategory(Notification.CATEGORY_ALARM)
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_delete,"إيقاف الأذان",stopPI).build()).build();
    }
    @Override public void onDestroy(){if(player!=null){try{player.stop();}catch(Exception ignored){}player.release();player=null;}super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
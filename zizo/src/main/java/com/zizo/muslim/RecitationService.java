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

public class RecitationService extends Service {
    public static final String ACTION_PLAY="com.zizo.muslim.RECITATION_PLAY";
    public static final String ACTION_PAUSE="com.zizo.muslim.RECITATION_PAUSE";
    public static final String ACTION_STOP="com.zizo.muslim.RECITATION_STOP";
    private static final String CH="recitation_playback_v2";
    private static final int ID=5201;
    private MediaPlayer player;
    private String lastTitle="تلاوة القرآن الكريم";
    private boolean starting=false;

    public static void createChannel(android.content.Context context){
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel channel=new NotificationChannel(CH,"تشغيل التلاوات",NotificationManager.IMPORTANCE_LOW);
            channel.setSound(null,null);
            ((NotificationManager)context.getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        }
    }
    @Override public void onCreate(){super.onCreate();createChannel(this);}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null)return START_NOT_STICKY;
        String action=intent.getAction();
        if(ACTION_STOP.equals(action)){stopPlayer();stopSelf();notifyWeb("stopped");return START_NOT_STICKY;}
        if(ACTION_PAUSE.equals(action)){if(player!=null){try{if(player.isPlaying())player.pause();}catch(Exception ignored){}}notifyWeb("paused");return START_NOT_STICKY;}
        if(!ACTION_PLAY.equals(action))return START_NOT_STICKY;
        final String url=intent.getStringExtra("url");
        lastTitle=intent.getStringExtra("title")==null?"تلاوة القرآن الكريم":intent.getStringExtra("title");
        if(url==null||!url.startsWith("https://")){notifyWeb("error");stopSelf();return START_NOT_STICKY;}
        startForeground(ID,buildNotification("جارٍ تحضير التلاوة"));
        stopPlayer();
        try{
            player=new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            player.setDataSource(url);
            starting=true;
            player.setOnPreparedListener(p->{starting=false;p.start();updateNotification("التلاوة تعمل");notifyWeb("playing");});
            player.setOnCompletionListener(p->{notifyWeb("ended");stopPlayer();stopSelf();});
            player.setOnErrorListener((p,what,extra)->{notifyWeb("error");stopPlayer();stopSelf();return true;});
            player.prepareAsync();
        }catch(Exception e){notifyWeb("error");stopPlayer();stopSelf();}
        return START_NOT_STICKY;
    }
    private void notifyWeb(String state){RihlatMainActivity.notifyAudio(state);}
    private Notification buildNotification(String status){
        Intent i=new Intent(this,RihlatMainActivity.class);
        PendingIntent open=PendingIntent.getActivity(this,5201,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent stop=new Intent(this,RecitationService.class);stop.setAction(ACTION_STOP);
        PendingIntent stopPI=PendingIntent.getService(this,5202,stop,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CH):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("رحلة المسلم • "+lastTitle)
            .setContentText(status).setContentIntent(open).setOngoing(true).setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause,"إيقاف",stopPI).build()).build();
    }
    private void updateNotification(String status){
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(ID,buildNotification(status));
    }
    private void stopPlayer(){
        if(player!=null){try{player.reset();player.release();}catch(Exception ignored){}player=null;}
        starting=false;
    }
    @Override public void onDestroy(){stopPlayer();super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}
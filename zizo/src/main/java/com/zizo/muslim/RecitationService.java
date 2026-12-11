package com.zizo.muslim;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.NotificationChannel;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import android.media.MediaPlayer;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.os.Build;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;

public class RecitationService extends Service {
    public static final String ACTION_PLAY="com.zizo.muslim.RECITATION_PLAY";
    public static final String ACTION_PAUSE="com.zizo.muslim.RECITATION_PAUSE";
    public static final String ACTION_RESUME="com.zizo.muslim.RECITATION_RESUME";
    public static final String ACTION_STOP="com.zizo.muslim.RECITATION_STOP";
    public static final String ACTION_SEEK="com.zizo.muslim.RECITATION_SEEK";
    public static final String ACTION_REPEAT="com.zizo.muslim.RECITATION_REPEAT";
    private static final String CHANNEL="recitation_playback_v3";
    private static final int NOTIFICATION_ID=5201;
    private MediaPlayer player;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private AudioManager audioManager;
    private AudioManager.OnAudioFocusChangeListener focusListener;
    private android.media.AudioFocusRequest focusRequest;
    private String title="القرآن الكريم";
    private String activeUrl=null;
    private boolean prepared=false,loop=false,foreground=false;
    private int generation=0;
    private long lastAudioSavedAt=0L;
    private static final String SAVED_AUDIO="rihlat_recitation_position_v37";

    private final Runnable updater=new Runnable(){
        @Override public void run(){
            if(player!=null&&prepared) {
                try {
                    RihlatMainActivity.notifyAudioProgress(player.getCurrentPosition(),Math.max(0,player.getDuration()));
                    if(System.currentTimeMillis()-lastAudioSavedAt>=4500L)savePlaybackPosition();
                }catch(Exception ignored){}
            }
            if(player!=null)handler.postDelayed(this,650);
        }
    };
    @Override public void onCreate(){
        super.onCreate();createChannel(this);
        audioManager=(AudioManager)getSystemService(AUDIO_SERVICE);
        focusListener=focus->{
            if(focus==AudioManager.AUDIOFOCUS_LOSS||focus==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT){
                if(player!=null&&prepared&&player.isPlaying()){player.pause();RihlatMainActivity.notifyAudio("paused");updateNotification("متوقف مؤقتًا");}
            }
        };
    }
    public static void createChannel(Context ctx){
        if(Build.VERSION.SDK_INT<26)return;
        NotificationManager manager=(NotificationManager)ctx.getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"تشغيل القرآن في الخلفية",NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null,null);manager.createNotificationChannel(channel);
    }
    private boolean requestFocus(){
        if(audioManager==null)return true;
        if(Build.VERSION.SDK_INT>=26){
            AudioAttributes aa=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
            focusRequest=new android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(aa)
                .setOnAudioFocusChangeListener(focusListener).setWillPauseWhenDucked(true).build();
            return audioManager.requestAudioFocus(focusRequest)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        }
        return audioManager.requestAudioFocus(focusListener,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }
    private void abandonFocus(){
        if(audioManager==null)return;
        if(Build.VERSION.SDK_INT>=26){if(focusRequest!=null)audioManager.abandonAudioFocusRequest(focusRequest);}
        else audioManager.abandonAudioFocus(focusListener);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null)return START_NOT_STICKY;
        final String action=intent.getAction();
        if(ACTION_STOP.equals(action)){RihlatMainActivity.notifyAudio("stopped");stopSelf();return START_NOT_STICKY;}
        if(ACTION_REPEAT.equals(action)){loop=intent.getBooleanExtra("repeat",false);if(player!=null)player.setLooping(loop);return START_STICKY;}
        if(ACTION_SEEK.equals(action)){
            int pos=intent.getIntExtra("position",0);
            if(player!=null&&prepared){try{player.seekTo(Math.max(0,Math.min(pos,player.getDuration())));}catch(Exception ignored){}}
            return START_STICKY;
        }
        if(ACTION_PAUSE.equals(action)){
            if(player!=null&&prepared&&player.isPlaying()){
                player.pause();updateNotification("متوقف مؤقتًا");
                RihlatMainActivity.notifyAudio("paused");
            }
            return START_STICKY;
        }
        if(ACTION_RESUME.equals(action)){
            if(player!=null&&prepared&&!player.isPlaying()&&requestFocus()){
                player.start();updateNotification("تعمل الآن");
                RihlatMainActivity.notifyAudio("playing");
            }
            return START_STICKY;
        }
        if(!ACTION_PLAY.equals(action))return START_NOT_STICKY;
        final String url=intent.getStringExtra("url");
        if(url==null||!url.startsWith("https://")||url.length()>1024){RihlatMainActivity.notifyAudio("error");stopSelf();return START_NOT_STICKY;}
        title=intent.getStringExtra("title")==null?"تلاوة القرآن الكريم":intent.getStringExtra("title");
        loop=intent.getBooleanExtra("repeat",false);
        final int startAt=Math.max(0,Math.min(6*60*60*1000,intent.getIntExtra("position",0)));
        if(url.equals(activeUrl)&&player!=null&&prepared){
            player.setLooping(loop);
            if(startAt>0)try{player.seekTo(Math.min(startAt,Math.max(0,player.getDuration()-1300)));}catch(Exception ignored){}
            if(requestFocus()){player.start();updateNotification("تعمل الآن");RihlatMainActivity.notifyAudio("playing");}
            return START_STICKY;
        }
        if(!foreground){startForeground(NOTIFICATION_ID,notification("جارٍ التحميل"));foreground=true;}
        releasePlayer();
        activeUrl=url;
        final int gen=++generation;
        try{
            player=new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            player.setDataSource(url);
            player.setLooping(loop);
            player.setOnPreparedListener(p->{
                if(p!=player||gen!=generation)return;
                prepared=true;
                if(startAt>0){
                    try{p.seekTo(Math.min(startAt,Math.max(0,p.getDuration()-1300)));}
                    catch(Exception ignored){}
                }
                if(requestFocus()){p.start();updateNotification("تعمل الآن");RihlatMainActivity.notifyAudio("playing");}
                else {updateNotification("الصوت مستخدم من تطبيق آخر");RihlatMainActivity.notifyAudio("paused");}
            });
            player.setOnInfoListener((p,what,extra)->{
                if(p!=player||gen!=generation)return false;
                if(what==MediaPlayer.MEDIA_INFO_BUFFERING_START){
                    updateNotification("جارٍ تحميل الصوت...");
                    RihlatMainActivity.notifyAudio("buffering");
                }else if(what==MediaPlayer.MEDIA_INFO_BUFFERING_END&&prepared&&p.isPlaying()){
                    updateNotification("تعمل الآن");
                    RihlatMainActivity.notifyAudio("playing");
                }
                return false;
            });
            player.setOnCompletionListener(p->{
                if(p==player&&gen==generation){RihlatMainActivity.notifyAudio("ended");stopSelf();}
            });
            player.setOnErrorListener((p,what,extra)->{
                if(p==player&&gen==generation){RihlatMainActivity.notifyAudio("error");stopSelf();}
                return true;
            });
            player.prepareAsync();
            handler.removeCallbacks(updater);handler.post(updater);
        }catch(Exception e){RihlatMainActivity.notifyAudio("error");stopSelf();}
        return START_STICKY;
    }
    private Notification notification(String description){
        Intent go=new Intent(this,RihlatMainActivity.class);
        PendingIntent open=PendingIntent.getActivity(this,5201,go,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent stop=new Intent(this,RecitationService.class);stop.setAction(ACTION_STOP);
        PendingIntent stopAction=PendingIntent.getService(this,5202,stop,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        boolean paused=player!=null&&prepared&&!player.isPlaying();
        Intent control=new Intent(this,RecitationService.class);
        control.setAction(paused?ACTION_RESUME:ACTION_PAUSE);
        PendingIntent controlAction=PendingIntent.getService(this,5203,control,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("رحلة المسلم • "+title).setContentText(description)
            .setContentIntent(open).setOngoing(true).setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(new Notification.Action.Builder(paused?android.R.drawable.ic_media_play:
                android.R.drawable.ic_media_pause,paused?"متابعة":"إيقاف مؤقت",controlAction).build())
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"إنهاء",stopAction).build())
            .build();
    }
    private void updateNotification(String message){
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(NOTIFICATION_ID,notification(message));
    }

    /** Playback position survives closing the WebView while this service stays alive. */
    private void savePlaybackPosition(){
        if(!prepared||player==null||activeUrl==null)return;
        try{
            int position=player.getCurrentPosition(),duration=Math.max(0,player.getDuration());
            getSharedPreferences(SAVED_AUDIO,MODE_PRIVATE).edit()
                .putString("url",activeUrl).putString("title",title)
                .putInt("position",position).putInt("duration",duration)
                .putLong("savedAt",System.currentTimeMillis()).apply();
            lastAudioSavedAt=System.currentTimeMillis();
        }catch(Exception ignored){}
    }
    public static String lastPlaybackJson(Context ctx){
        JSONObject j=new JSONObject();
        SharedPreferences p=ctx.getSharedPreferences(SAVED_AUDIO,Context.MODE_PRIVATE);
        try{
            j.put("url",p.getString("url",""));
            j.put("position",p.getInt("position",0));
            j.put("duration",p.getInt("duration",0));
            j.put("title",p.getString("title",""));
            j.put("savedAt",p.getLong("savedAt",0L));
        }catch(Exception ignored){}
        return j.toString();
    }

    private void releasePlayer(){
        handler.removeCallbacks(updater);prepared=false;
        if(player!=null){try{player.reset();player.release();}catch(Exception ignored){}player=null;}
        activeUrl=null;
    }
    @Override public void onDestroy(){
        savePlaybackPosition();
        releasePlayer();abandonFocus();foreground=false;super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}
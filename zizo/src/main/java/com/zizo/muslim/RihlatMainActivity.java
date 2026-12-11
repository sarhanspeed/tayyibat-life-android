package com.zizo.muslim;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.media.Ringtone;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.GeolocationPermissions;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.io.ByteArrayOutputStream;
import java.util.Locale;

public class RihlatMainActivity extends Activity {
    private static java.lang.ref.WeakReference<RihlatMainActivity> current=new java.lang.ref.WeakReference<>(null);
    public static void notifyAudio(String state){RihlatMainActivity activity=current.get();if(activity!=null)activity.js("window.onNativeAudio("+jsonString(state)+")");}
    public static void notifyAudioProgress(int pos,int duration){RihlatMainActivity a=current.get();if(a!=null)a.js("window.onNativeAudioProgress("+pos+","+duration+")");}

    private static final int LOCATION_PERMISSION = 101, NOTIFICATION_PERMISSION = 102, MICROPHONE_PERMISSION=103, CHOOSE_ADHAN=141, IMPORT_BACKUP=142;
    private QiblaSensorEngine compass;
    private boolean compassEnabled=false;
    private SpeechReviewEngine speech;
    private boolean pendingOnlineRecognition=false;
    private WebView web;
    private boolean mushafImmersive=false;
    private LocationManager locations;
    private LocationListener locationListener;
    private SensorManager sensors;
    private Sensor rotation, accelerometer, magnetometer;
    private final float[] accel = new float[3], mag = new float[3];
    private boolean accelReady=false,magReady=false,locationDelivered=false;
    private double currentLat=31.0409,currentLon=31.3785;
    private Ringtone testRingtone;
    private static String jsonString(String text) { return JSONObject.quote(text == null ? "" : text); }

    @SuppressLint("SetJavaScriptEnabled")
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        current=new java.lang.ref.WeakReference<>(this);
        getWindow().setStatusBarColor(Color.rgb(6,54,46));
        getWindow().setNavigationBarColor(Color.rgb(255,253,248));
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        locations = (LocationManager)getSystemService(LOCATION_SERVICE);
        sensors=(SensorManager)getSystemService(SENSOR_SERVICE);
        rotation=sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        accelerometer=sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        magnetometer=sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        compass=new QiblaSensorEngine(this,new QiblaSensorEngine.Listener(){
            @Override public void onHeading(double degrees){js(String.format(Locale.US,"window.onNativeHeading(%.2f)",degrees));}
            @Override public void onCalibration(String quality){js("window.onNativeSensorAccuracy("+jsonString(quality)+")");}
            @Override public void onStatus(String code,String details){
                js("window.onNativeCompassDiagnostics("+jsonString(code)+","+jsonString(details)+")");
            }
        });
        speech=new SpeechReviewEngine(this,(status,transcript)->js("window.onTasmiResult("+jsonString(status)+","+jsonString(transcript)+")"));
        web=new WebView(this);
        web.setBackgroundColor(Color.rgb(247,246,239));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(true);
        web.getSettings().setAllowContentAccess(true);
        web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.getSettings().setGeolocationEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view,android.webkit.WebResourceRequest request){
                Uri uri=request.getUrl();
                if(uri!=null&&"file".equals(uri.getScheme())&&"android_asset".equals(uri.getHost()))return false;
                if(uri!=null){try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}catch(Exception ignored){}}
                return true;
            }
        });
        web.getSettings().setAllowFileAccessFromFileURLs(false);
        web.getSettings().setAllowUniversalAccessFromFileURLs(false);
        web.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                callback.invoke(origin,hasLocationPermission(),false);
            }
        });
        web.addJavascriptInterface(new NativeBridge(),"NativeAndroid");
        setContentView(web);
        web.loadUrl("file:///android_asset/v3.html");
        PrayerScheduler.createChannels(this);
        RecitationService.createChannel(this);
        // Daily reminders start after the first launch even when network prayer API is offline.
        if(!PrayerScheduler.hasSavedSchedule(this))DailyReminderReceiver.restore(this);
    }


    /**
     * A true Android immersive READING mode. No special permission is needed.
     * Restore both bars on exit so ordinary tabs retain normal navigation.
     * The user can temporarily reveal system bars with an edge swipe.
     */
    private void applyMushafImmersive(boolean enabled){
        mushafImmersive=enabled;
        View decor=getWindow().getDecorView();
        if(Build.VERSION.SDK_INT>=30){
            android.view.WindowInsetsController controller=decor.getWindowInsetsController();
            if(controller!=null){
                if(enabled){
                    controller.setSystemBarsBehavior(
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    controller.hide(android.view.WindowInsets.Type.systemBars());
                }else {
                    controller.show(android.view.WindowInsets.Type.systemBars());
                    decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
                }
            }
        }else {
            if(enabled)decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|
                View.SYSTEM_UI_FLAG_FULLSCREEN|
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            else decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
    }

    private void js(String expression) {
        runOnUiThread(()->{if(web!=null)web.evaluateJavascript(expression,null);});
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }

    private void requestGPS() {
        if(!hasLocationPermission()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},LOCATION_PERMISSION);
        }else locate();
    }

    @SuppressLint("MissingPermission")
    private void locate() {
        if(!hasLocationPermission())return;
        locationDelivered=false;
        if(locationListener!=null)locations.removeUpdates(locationListener);
        locationListener=l->{
            if(locationDelivered||l==null)return;
            locationDelivered=true;
            currentLat=l.getLatitude();currentLon=l.getLongitude();if(compass!=null)compass.setLocation(currentLat,currentLon);
            js(String.format(Locale.US,"window.onNativeLocation(%.8f,%.8f,%.2f)",currentLat,currentLon,l.getAccuracy()));
            try{locations.removeUpdates(locationListener);}catch(Exception ignored){}
        };
        boolean requested=false;
        try {
            if(locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locations.requestLocationUpdates(LocationManager.GPS_PROVIDER,1200,0,locationListener,Looper.getMainLooper());requested=true;
            }
            if(locations.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locations.requestLocationUpdates(LocationManager.NETWORK_PROVIDER,1200,0,locationListener,Looper.getMainLooper());requested=true;
            }
        } catch(Exception e){js("window.onNativeLocationError("+jsonString("تعذر الوصول إلى خدمة الموقع")+")");return;}
        if(!requested) {
            js("window.onNativeLocationError("+jsonString("الموقع مغلق. افتح GPS من إعدادات الهاتف")+")");return;
        }
        final LocationListener pending=locationListener;
        web.postDelayed(()->{
            if(!locationDelivered&&locationListener==pending&&!isFinishing()) {
                try{locations.removeUpdates(pending);}catch(Exception ignored){}
                js("window.onNativeLocationError("+jsonString("انتهت مهلة GPS، اختر مدينة أو تحرك لمكان مفتوح")+")");
            }
        },24000);
    }

    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==LOCATION_PERMISSION){
            if(hasLocationPermission())locate();
            else js("window.onNativeLocationError("+jsonString("تم رفض إذن الموقع. افتح أذونات التطبيق وأعد المحاولة")+")");
        } else if(code==NOTIFICATION_PERMISSION) {
            if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
                PrayerScheduler.restore(this);
            js("window.onAlarmStatus("+jsonString(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED?"تم السماح بإشعارات الصلاة":"إشعارات الصلاة غير مسموحة بعد")+")");
        } else if(code==MICROPHONE_PERMISSION) {
            if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)speech.start(pendingOnlineRecognition);
            else js("window.onTasmiResult('error',"+jsonString("تم رفض إذن الميكروفون")+")");
        }
    }

    private void requestNotifications(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFICATION_PERMISSION);
        }else js("window.onAlarmStatus("+jsonString("إشعارات الصلاة مسموحة على هذا الجهاز")+")");
    }
    private String alarmPermissionsJson(){
        boolean notifications=Build.VERSION.SDK_INT<33||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;
        NotificationManager manager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if(manager!=null)notifications=notifications&&manager.areNotificationsEnabled();
        JSONObject payload=new JSONObject();
        try{
            payload.put("notifications",notifications);
            payload.put("exact",PrayerScheduler.hasExactPermission(this));
            payload.put("fullScreenPermission",AdhanAlertManager.permissionGranted(this));
            payload.put("fullScreenEnabled",AdhanAlertManager.wantsFullScreen(this));
            payload.put("scheduleConfigured",PrayerScheduler.hasSavedSchedule(this));
            if(Build.VERSION.SDK_INT>=26&&manager!=null){
                NotificationChannel adhan=manager.getNotificationChannel(AdhanAlertManager.CHANNEL);
                NotificationChannel early=manager.getNotificationChannel(PrayerScheduler.CH_PRE);
                NotificationChannel daily=manager.getNotificationChannel(PrayerScheduler.CH_DHIKR);
                payload.put("adhanChannel",adhan==null||adhan.getImportance()!=NotificationManager.IMPORTANCE_NONE);
                payload.put("earlyChannel",early==null||early.getImportance()!=NotificationManager.IMPORTANCE_NONE);
                payload.put("dailyChannel",daily==null||daily.getImportance()!=NotificationManager.IMPORTANCE_NONE);
            }
            android.os.PowerManager power=(android.os.PowerManager)getSystemService(POWER_SERVICE);
            if(power!=null){
                payload.put("powerSaver",power.isPowerSaveMode());
                if(Build.VERSION.SDK_INT>=23)
                    payload.put("batteryUnrestricted",power.isIgnoringBatteryOptimizations(getPackageName()));
            }
        }catch(Exception ignored){}
        return payload.toString();
    }
    private void openExactAlarmSettings(){
        if(Build.VERSION.SDK_INT>=31){
            AlarmManager alarms=(AlarmManager)getSystemService(ALARM_SERVICE);
            if(!alarms.canScheduleExactAlarms()) {
                try{startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));}
                catch(Exception e){startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
                return;
            }
        }
        js("window.onAlarmStatus("+jsonString("التنبيهات الدقيقة متاحة")+")");
    }

    public class NativeBridge{
        @JavascriptInterface public void setMushafImmersive(boolean enabled){
            runOnUiThread(()->applyMushafImmersive(enabled));
        }
        @JavascriptInterface public void setCompassEnabled(boolean enable){
            runOnUiThread(()->{
                compassEnabled=enable;
                if(compass!=null){
                    if(enable)compass.start();
                    else compass.stop();
                }
            });
        }
        @JavascriptInterface public void restartCompass(){
            runOnUiThread(()->{
                compassEnabled=true;
                if(compass!=null)compass.restart();
            });
        }
        @JavascriptInterface public void requestLocation(){runOnUiThread(()->requestGPS());}
        @JavascriptInterface public void requestLocationSilently(){/* permission only when user explicitly requests location */}
        @JavascriptInterface public void openMaps(double lat,double lon) {
            runOnUiThread(()->startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse(String.format(Locale.US,"https://www.google.com/maps/search/?api=1&query=%.7f%%2C%.7f",lat,lon)))));
        }
        @JavascriptInterface public void openLocationSettings(){
            runOnUiThread(()->startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
        }
        @JavascriptInterface public void requestNotificationPermission(){runOnUiThread(()->requestNotifications());}
        @JavascriptInterface public void setFullScreenAdhanEnabled(boolean enabled){
            runOnUiThread(()->{
                AdhanAlertManager.setFullScreen(RihlatMainActivity.this,enabled);
                js("window.onNativeAlarmPermissionState("+alarmPermissionsJson()+")");
            });
        }
        @JavascriptInterface public void requestFullScreenAdhanPermission(){
            runOnUiThread(()->AdhanAlertManager.openPermissionSettings(RihlatMainActivity.this));
        }
        @JavascriptInterface public String getAlarmPermissionState(){
            return alarmPermissionsJson();
        }
        @JavascriptInterface public void openBatterySettings(){
            runOnUiThread(()->{
                Intent settings=new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                try{startActivity(settings);}
                catch(Exception ignored){
                    Intent fallback=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:"+getPackageName()));
                    try{startActivity(fallback);}catch(Exception ignored2){}
                }
            });
        }
        @JavascriptInterface public void setPrayerDoneToday(String key,boolean done){
            if(PrayerCompletionStore.isPrayerKey(key))
                PrayerCompletionStore.setToday(RihlatMainActivity.this,key,done);
        }
        @JavascriptInterface public String getCompletedPrayers(){
            return PrayerCompletionStore.todayJson(RihlatMainActivity.this);
        }
        @JavascriptInterface public void scheduleAdhanTestInMinute(){
            runOnUiThread(()->{
                try{
                    long when=System.currentTimeMillis()+60000L;
                    Intent event=new Intent(RihlatMainActivity.this,PrayerAlarmReceiver.class);
                    event.setAction("com.zizo.muslim.ONE_MINUTE_ADHAN_TEST");
                    event.putExtra("kind","prayer");
                    event.putExtra("prayer_key","Fajr");
                    event.putExtra("prayer","تجربة الأذان");
                    event.putExtra("mode","adhan");
                    event.putExtra("scheduled_at",when);
                    event.putExtra("city","اختبار شاشة الأذان");
                    event.putExtra("timezone","");
                    event.putExtra("preview",true);
                    event.putExtra("screen_test",true);
                    PendingIntent pi=PendingIntent.getBroadcast(
                        RihlatMainActivity.this,9101,event,
                        PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                    AlarmManager alarm=(AlarmManager)getSystemService(ALARM_SERVICE);
                    PrayerScheduler.setAlarm(RihlatMainActivity.this,alarm,when,pi,true);
                    String info="تم ضبط اختبار أذان بعد دقيقة. اقفل الشاشة وجرب. ";
                    info+=PrayerScheduler.hasExactPermission(RihlatMainActivity.this)
                        ?"التنبيه الدقيق مسموح.":"⚠️ صلاحية التنبيه الدقيق غير مسموحة؛ قد يتأخر الاختبار.";
                    js("window.onAlarmStatus("+jsonString(info)+")");
                }catch(Exception e){
                    js("window.onAlarmStatus("+jsonString("تعذر ضبط الاختبار: "+e.getMessage())+")");
                }
            });
        }
        @JavascriptInterface public void previewAdhanScreen(){
            runOnUiThread(()->{
                Intent preview=new Intent(RihlatMainActivity.this,AdhanAlertActivity.class);
                preview.putExtra(AdhanAlertManager.EXTRA_KEY,"Fajr");
                preview.putExtra(AdhanAlertManager.EXTRA_PRAYER,"الفجر");
                preview.putExtra(AdhanAlertManager.EXTRA_WHEN,System.currentTimeMillis());
                preview.putExtra(AdhanAlertManager.EXTRA_CITY,"معاينة • رحلة المسلم");
                preview.putExtra(AdhanAlertManager.EXTRA_TIMEZONE,"");
                preview.putExtra(AdhanAlertManager.EXTRA_PREVIEW,true);
                startActivity(preview);
            });
        }
        @JavascriptInterface public void setDailyReminderEnabled(boolean enabled){
            runOnUiThread(()->DailyReminderReceiver.plan(RihlatMainActivity.this,enabled));
        }
        @JavascriptInterface public void requestExactAlarmPermission(){runOnUiThread(()->openExactAlarmSettings());}
        @JavascriptInterface public void schedulePrayerAlarms(String payload) {
            runOnUiThread(()->{
                try{
                    JSONObject j=new JSONObject(payload);
                    if(j.has("lat"))currentLat=j.getDouble("lat");
                    if(j.has("lon"))currentLon=j.getDouble("lon");
                    if(compass!=null)compass.setLocation(currentLat,currentLon);
                    String feedback=PrayerScheduler.saveAndSchedule(RihlatMainActivity.this,j);
                    js("window.onAlarmStatus("+jsonString(feedback)+")");
                }catch(Exception e){js("window.onAlarmStatus("+jsonString("تعذر جدولة المواقيت: "+e.getMessage())+")");}
            });
        }
        @JavascriptInterface public void playRecitation(String url,String reciter,String surah,boolean repeat){
            sendRecitation(url,reciter,surah,repeat,0);
        }
        @JavascriptInterface public void playRecitationAt(String url,String title,int position,boolean repeat){
            sendRecitation(url,title,"",repeat,position);
        }
        @JavascriptInterface public String getLastNativeRecitation(){
            return RecitationService.lastPlaybackJson(RihlatMainActivity.this);
        }
        private void sendRecitation(String url,String reciter,String surah,boolean repeat,int pos){
            runOnUiThread(()->{
                if(!approvedAudio(url)){js("window.onNativeAudio('error')");return;}
                Intent intent=new Intent(RihlatMainActivity.this,RecitationService.class);
                intent.setAction(RecitationService.ACTION_PLAY);
                intent.putExtra("url",url);
                String caption=reciter==null?"القرآن الكريم":reciter;
                if(surah!=null&&!surah.trim().isEmpty())caption+=" • "+surah;
                intent.putExtra("title",caption);
                intent.putExtra("position",Math.max(0,Math.min(pos,21600000)));
                intent.putExtra("repeat",repeat);
                try{
                    if(Build.VERSION.SDK_INT>=26)startForegroundService(intent);
                    else startService(intent);
                }catch(Exception e){js("window.onNativeAudio('error')");}
            });
        }
        @JavascriptInterface public void seekRecitation(int milliseconds){
            runOnUiThread(()->{Intent i=new Intent(RihlatMainActivity.this,RecitationService.class);
                i.setAction(RecitationService.ACTION_SEEK);i.putExtra("position",milliseconds);startService(i);});
        }
        @JavascriptInterface public void setRepeatRecitation(boolean repeat){
            runOnUiThread(()->{Intent i=new Intent(RihlatMainActivity.this,RecitationService.class);
                i.setAction(RecitationService.ACTION_REPEAT);i.putExtra("repeat",repeat);startService(i);});
        }
        @JavascriptInterface public void pauseRecitation(){
            runOnUiThread(()->{Intent i=new Intent(RihlatMainActivity.this,RecitationService.class);i.setAction(RecitationService.ACTION_PAUSE);startService(i);});
        }
        @JavascriptInterface public void stopRecitation(){
            runOnUiThread(()->{Intent i=new Intent(RihlatMainActivity.this,RecitationService.class);i.setAction(RecitationService.ACTION_STOP);startService(i);});
        }
        @JavascriptInterface public void startMemorization(int ayah,String text,boolean allowService){
            runOnUiThread(()->{
                pendingOnlineRecognition=allowService;
                if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MICROPHONE_PERMISSION);
                else speech.start(allowService);
            });
        }
        @JavascriptInterface public void cancelMemorization(){
            runOnUiThread(()->{if(speech!=null)speech.cancel();});
        }
        @JavascriptInterface public void finishMemorization(){
            runOnUiThread(()->{if(speech!=null)speech.stopAndReview();});
        }
        @JavascriptInterface public void chooseAdhanSound(){runOnUiThread(()->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("audio/*");i.addCategory(Intent.CATEGORY_OPENABLE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i,CHOOSE_ADHAN);
        });}
        @JavascriptInterface public void saveAdhanSource(String source){
            if(!"custom".equals(source))source="adhan";
            final String selected=source;
            getSharedPreferences("rihlat_audio",MODE_PRIVATE).edit().putString("adhan_source",selected).apply();
        }
        @JavascriptInterface public void exportBackup(String payload){runOnUiThread(()->{
            if(payload==null||payload.length()>750000)return;
            Intent i=new Intent(Intent.ACTION_SEND);i.setType("application/json");
            i.putExtra(Intent.EXTRA_TEXT,payload);
            startActivity(Intent.createChooser(i,"احفظ أو أرسل بيانات رحلة المسلم"));
        });}
        @JavascriptInterface public void importBackup(){runOnUiThread(()->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/json","text/plain"});
            startActivityForResult(i,IMPORT_BACKUP);
        });}
        @JavascriptInterface public void testAdhan(){
            runOnUiThread(()->{
                Intent i=new Intent(RihlatMainActivity.this,AdhanService.class);
                i.setAction(AdhanService.ACTION_PLAY);
                i.putExtra("prayer","تجربة الأذان");
                try{if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}catch(Exception e){js("window.onAlarmStatus("+jsonString("تعذر تشغيل تجربة الأذان")+")");}
            });
        }
        @JavascriptInterface public void testTone(){
            runOnUiThread(()->{
                try{if(testRingtone!=null)testRingtone.stop();testRingtone=RingtoneManager.getRingtone(RihlatMainActivity.this,RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));if(testRingtone!=null)testRingtone.play();}
                catch(Exception e){js("window.onAlarmStatus("+jsonString("تعذر تجربة الرنّة")+")");}
            });
        }
        @JavascriptInterface public void haptic() {
            runOnUiThread(()->{
                try{Vibrator v=(Vibrator)getSystemService(VIBRATOR_SERVICE);if(v!=null&&v.hasVibrator())v.vibrate(VibrationEffect.createOneShot(22,VibrationEffect.DEFAULT_AMPLITUDE));}catch(Exception ignored){}
            });
        }
        @JavascriptInterface public void httpGet(int requestId,String url) {
            if(!(url.startsWith("https://api.aladhan.com/")||
                 url.startsWith("https://api.alquran.cloud/")||
                 url.startsWith("https://mp3quran.net/api/")||
                 url.startsWith("https://www.mp3quran.net/api/"))){
                js("window.__nativeNetworkResponse("+requestId+",false,"+jsonString("المصدر غير مسموح")+")");return;
            }
            new Thread(()->{
                HttpURLConnection connection=null;
                try{
                    connection=(HttpURLConnection)new URL(url).openConnection();
                    connection.setConnectTimeout(13000);connection.setReadTimeout(19000);
                    connection.setRequestProperty("Accept","application/json");
                    connection.setRequestProperty("User-Agent","RihlatAlMuslim/3.0");
                    int status=connection.getResponseCode();
                    if(status<200||status>=300)throw new Exception("HTTP "+status);
                    ByteArrayOutputStream b=new ByteArrayOutputStream();
                    byte[] buffer=new byte[8192];int count;InputStream stream=connection.getInputStream();
                    while((count=stream.read(buffer))!=-1){b.write(buffer,0,count);if(b.size()>4000000)throw new Exception("Response too large");}
                    stream.close();String result=new String(b.toByteArray(),StandardCharsets.UTF_8);
                    js("window.__nativeNetworkResponse("+requestId+",true,"+jsonString(result)+")");
                }catch(Exception e){js("window.__nativeNetworkResponse("+requestId+",false,"+jsonString(e.getMessage())+")");}
                finally{if(connection!=null)connection.disconnect();}
            }).start();
        }
    }

    private static boolean approvedAudio(String value){
        try{
            if(value==null||value.length()>1024)return false;
            URL u=new URL(value);
            if(!"https".equalsIgnoreCase(u.getProtocol())||u.getUserInfo()!=null)return false;
            String host=u.getHost().toLowerCase(Locale.ROOT);
            return host.equals("cdn.islamic.network") || host.equals("cdn.mp3quran.net") ||
                   host.equals("mp3quran.net") || host.endsWith(".mp3quran.net");
        }catch(Exception e){return false;}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        try{
            if(request==CHOOSE_ADHAN){
                String type=getContentResolver().getType(uri);
                if(type!=null&&!type.startsWith("audio/"))throw new Exception("الملف ليس ملفًا صوتيًا");
                getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                getSharedPreferences("rihlat_audio",MODE_PRIVATE).edit()
                    .putString("adhan_uri",uri.toString()).putString("adhan_source","custom").apply();
                js("window.onAdhanFileSelected("+jsonString(uri.getLastPathSegment())+")");
            }else if(request==IMPORT_BACKUP){
                ByteArrayOutputStream buffer=new ByteArrayOutputStream();
                try(InputStream stream=getContentResolver().openInputStream(uri)){
                    if(stream==null)throw new Exception("تعذر قراءة الملف");
                    byte[] buf=new byte[8192];int n;
                    while((n=stream.read(buf))!=-1){buffer.write(buf,0,n);if(buffer.size()>750000)throw new Exception("الملف كبير جدًا");}
                }
                js("window.onBackupImported("+jsonString(new String(buffer.toByteArray(),StandardCharsets.UTF_8))+")");
            }
        }catch(Exception e){
            js("window.onAlarmStatus("+jsonString("خطأ الملف: "+e.getMessage())+")");
        }
    }
    @Override protected void onResume(){
        super.onResume();
        if(mushafImmersive)applyMushafImmersive(true);
        if(compass!=null&&compassEnabled)compass.start();
        if(web!=null)web.onResume();
        if(PrayerScheduler.hasSavedSchedule(this))PrayerScheduler.restore(this);
        js("window.onNativePrayerCompletion && window.onNativePrayerCompletion("+PrayerCompletionStore.todayJson(this)+")");
        js("window.onNativeAlarmPermissionState && window.onNativeAlarmPermissionState("+alarmPermissionsJson()+")");
        js("window.onNativeSavedAudioPosition && window.onNativeSavedAudioPosition("+RecitationService.lastPlaybackJson(this)+")");
    }
    @Override protected void onPause(){
        if(compass!=null)compass.stop();
        if(locations!=null&&locationListener!=null)try{locations.removeUpdates(locationListener);}catch(Exception ignored){}
        if(web!=null)web.onPause();
        if(speech!=null)speech.cancel(); // Prevent recording while the application is in the background.
        super.onPause();
    }

    @Override public void onBackPressed(){
        web.evaluateJavascript("window.handleBack && window.handleBack()",res->{if(!"true".equals(res))RihlatMainActivity.super.onBackPressed();});
    }
    @Override protected void onDestroy(){
        if(locations!=null&&locationListener!=null)try{locations.removeUpdates(locationListener);}catch(Exception ignored){}
        if(speech!=null)speech.cancel();
        if(compass!=null)compass.stop();
        if(web!=null){web.destroy();web=null;}
        current.clear();
        super.onDestroy();
    }
}
package com.zizo.muslim;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlarmManager;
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

public class RihlatMainActivity extends Activity implements SensorEventListener {
    private static java.lang.ref.WeakReference<RihlatMainActivity> current=new java.lang.ref.WeakReference<>(null);
    public static void notifyAudio(String state){RihlatMainActivity activity=current.get();if(activity!=null)activity.js("window.onNativeAudio("+jsonString(state)+")");}

    private static final int LOCATION_PERMISSION = 101, NOTIFICATION_PERMISSION = 102;
    private WebView web;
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
        web=new WebView(this);
        web.setBackgroundColor(Color.rgb(247,246,239));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(true);
        web.getSettings().setAllowContentAccess(true);
        web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.getSettings().setGeolocationEnabled(true);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                callback.invoke(origin,hasLocationPermission(),false);
            }
        });
        web.addJavascriptInterface(new NativeBridge(),"NativeAndroid");
        setContentView(web);
        web.loadUrl("file:///android_asset/v2.html");
        PrayerScheduler.createChannels(this);
        RecitationService.createChannel(this);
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
            currentLat=l.getLatitude();currentLon=l.getLongitude();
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
            js("window.onAlarmStatus("+jsonString(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED?"تم السماح بإشعارات الصلاة":"إشعارات الصلاة غير مسموحة بعد")+")");
        }
    }

    private void requestNotifications(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFICATION_PERMISSION);
        }else js("window.onAlarmStatus("+jsonString("إشعارات الصلاة مسموحة على هذا الجهاز")+")");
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
        @JavascriptInterface public void requestExactAlarmPermission(){runOnUiThread(()->openExactAlarmSettings());}
        @JavascriptInterface public void schedulePrayerAlarms(String payload) {
            runOnUiThread(()->{
                try{
                    JSONObject j=new JSONObject(payload);
                    if(j.has("lat"))currentLat=j.getDouble("lat");
                    if(j.has("lon"))currentLon=j.getDouble("lon");
                    String feedback=PrayerScheduler.saveAndSchedule(RihlatMainActivity.this,j);
                    js("window.onAlarmStatus("+jsonString(feedback)+")");
                }catch(Exception e){js("window.onAlarmStatus("+jsonString("تعذر جدولة المواقيت: "+e.getMessage())+")");}
            });
        }
        @JavascriptInterface public void playRecitation(String url,String reciter,String surah){
            runOnUiThread(()->{
                if(!url.startsWith("https://")||url.length()>500){js("window.onNativeAudio('error')");return;}
                Intent intent=new Intent(RihlatMainActivity.this,RecitationService.class);
                intent.setAction(RecitationService.ACTION_PLAY);
                intent.putExtra("url",url);
                intent.putExtra("title",reciter+" • "+surah);
                try{if(Build.VERSION.SDK_INT>=26)startForegroundService(intent);else startService(intent);}catch(Exception e){js("window.onNativeAudio('error')");}
            });
        }
        @JavascriptInterface public void pauseRecitation(){
            runOnUiThread(()->{Intent i=new Intent(RihlatMainActivity.this,RecitationService.class);i.setAction(RecitationService.ACTION_PAUSE);startService(i);});
        }
        @JavascriptInterface public void stopRecitation(){
            runOnUiThread(()->{Intent i=new Intent(RihlatMainActivity.this,RecitationService.class);i.setAction(RecitationService.ACTION_STOP);startService(i);});
        }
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
                    connection.setRequestProperty("User-Agent","RihlatAlMuslim/2.0");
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
    @Override protected void onResume(){
        super.onResume();
        if(sensors!=null){
            if(rotation!=null)sensors.registerListener(this,rotation,SensorManager.SENSOR_DELAY_GAME);
            else {if(accelerometer!=null)sensors.registerListener(this,accelerometer,SensorManager.SENSOR_DELAY_UI);
                  if(magnetometer!=null)sensors.registerListener(this,magnetometer,SensorManager.SENSOR_DELAY_UI);}
        }
        if(web!=null)web.onResume();
        if(PrayerScheduler.hasSavedSchedule(this))PrayerScheduler.restore(this);
    }
    @Override protected void onPause(){
        if(sensors!=null)sensors.unregisterListener(this);
        if(locations!=null&&locationListener!=null)try{locations.removeUpdates(locationListener);}catch(Exception ignored){}
        if(web!=null)web.onPause();super.onPause();
    }
    @Override public void onSensorChanged(SensorEvent event){
        float[] matrix=new float[9],orientation=new float[3];
        if(event.sensor.getType()==Sensor.TYPE_ROTATION_VECTOR){SensorManager.getRotationMatrixFromVector(matrix,event.values);}
        else{
            if(event.sensor.getType()==Sensor.TYPE_ACCELEROMETER){System.arraycopy(event.values,0,accel,0,3);accelReady=true;}
            if(event.sensor.getType()==Sensor.TYPE_MAGNETIC_FIELD){System.arraycopy(event.values,0,mag,0,3);magReady=true;}
            if(!accelReady||!magReady||!SensorManager.getRotationMatrix(matrix,null,accel,mag))return;
        }
        SensorManager.getOrientation(matrix,orientation);
        double magnetic=Math.toDegrees(orientation[0]);
        double declination=new GeomagneticField((float)currentLat,(float)currentLon,0,System.currentTimeMillis()).getDeclination();
        double trueHeading=(magnetic+declination+360)%360;
        js(String.format(Locale.US,"window.onNativeHeading(%.2f)",trueHeading));
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
    @Override public void onBackPressed(){
        web.evaluateJavascript("window.handleBack && window.handleBack()",res->{if(!"true".equals(res))RihlatMainActivity.super.onBackPressed();});
    }
    @Override protected void onDestroy(){
        if(locations!=null&&locationListener!=null)try{locations.removeUpdates(locationListener);}catch(Exception ignored){}
        if(web!=null){web.destroy();web=null;}
        current.clear();
        super.onDestroy();
    }
}
package com.zizo.muslim;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.GeolocationPermissions;
import java.util.Locale;

public class MainActivity extends Activity implements SensorEventListener {
    private static final int LOCATION_REQUEST = 71;
    private WebView web;
    private LocationManager locations;
    private SensorManager sensors;
    private Sensor rotation;
    private LocationListener locationListener;
    private boolean locationDelivered = false;

    @SuppressLint("SetJavaScriptEnabled")
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        setContentView(web);
        web.setBackgroundColor(0xff092f28);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(true);
        web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.getSettings().setGeolocationEnabled(true);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                callback.invoke(origin, hasLocationPermission(), false);
            }
        });
        web.addJavascriptInterface(new NativeBridge(), "NativeAndroid");
        web.loadUrl("file:///android_asset/index.html");
        locations = (LocationManager)getSystemService(LOCATION_SERVICE);
        sensors = (SensorManager)getSystemService(SENSOR_SERVICE);
        rotation = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
    }

    private void js(String command) {
        runOnUiThread(() -> { if(web != null) web.evaluateJavascript(command, null); });
    }
    private String jsQuoted(String value) {
        return "'" + value.replace("\\","\\\\").replace("'","\\'").replace("\n"," ") + "'";
    }
    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
            || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    private void error(String message) {
        js("window.onNativeLocationError("+jsQuoted(message)+")");
    }
    private void requestLocation() {
        if(!hasLocationPermission()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},LOCATION_REQUEST);
        } else locate();
    }
    @SuppressLint("MissingPermission")
    private void locate() {
        if(!hasLocationPermission()) return;
        locationDelivered = false;
        boolean requested = false;
        if(locationListener != null) locations.removeUpdates(locationListener);
        locationListener = location -> {
            if(!locationDelivered && location != null) {
                locationDelivered = true;
                js(String.format(Locale.US,"window.onNativeLocation(%.8f,%.8f,%.1f)",location.getLatitude(),location.getLongitude(),location.getAccuracy()));
                locations.removeUpdates(locationListener);
            }
        };
        try {
            if(locations.isProviderEnabled(LocationManager.GPS_PROVIDER)){
                locations.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, locationListener, Looper.getMainLooper());
                requested = true;
            }
            if(locations.isProviderEnabled(LocationManager.NETWORK_PROVIDER)){
                locations.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 1000, 0, locationListener, Looper.getMainLooper());
                requested = true;
            }
        } catch(SecurityException ex){ error("إذن الموقع غير متاح");return; }
        if(!requested) {
            error("خدمة الموقع مغلقة. فعّل GPS من إعدادات الهاتف");
            return;
        }
        // Don't report success using stale last-known coordinates.
        web.postDelayed(() -> {
            if(!locationDelivered && !isFinishing()) {
                try { locations.removeUpdates(locationListener); }catch(Exception ignored){}
                error("انتهت مهلة تحديد الموقع، جرّب من مكان مفتوح أو اختر مدينة");
            }
        },25000);
    }
    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code,perms,results);
        if(code==LOCATION_REQUEST){
            if(hasLocationPermission())locate();
            else error("تم رفض إذن الموقع. فعّله من معلومات التطبيق");
        }
    }
    private void openMaps(double lat,double lon){
        Uri uri=Uri.parse("https://www.google.com/maps/search/?api=1&query="+lat+"%2C"+lon);
        startActivity(new Intent(Intent.ACTION_VIEW, uri));
    }
    public class NativeBridge {
        @JavascriptInterface public void requestLocation(){runOnUiThread(() -> MainActivity.this.requestLocation());}
        @JavascriptInterface public void openMaps(double lat,double lon){runOnUiThread(() -> MainActivity.this.openMaps(lat,lon));}
        @JavascriptInterface public void openLocationSettings(){runOnUiThread(() -> startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));}
    }
    @Override protected void onResume() {
        super.onResume();
        if(sensors != null && rotation != null) sensors.registerListener(this,rotation,SensorManager.SENSOR_DELAY_UI);
        if(web != null)web.onResume();
    }
    @Override protected void onPause() {
        if(sensors != null)sensors.unregisterListener(this);
        if(locations != null && locationListener != null)locations.removeUpdates(locationListener);
        if(web != null)web.onPause();
        super.onPause();
    }
    @Override public void onSensorChanged(SensorEvent event) {
        if(event.sensor.getType()!=Sensor.TYPE_ROTATION_VECTOR)return;
        float[] matrix=new float[9],orientation=new float[3];
        SensorManager.getRotationMatrixFromVector(matrix,event.values);
        SensorManager.getOrientation(matrix,orientation);
        float azimuth=(float)Math.toDegrees(orientation[0]);
        if(azimuth<0)azimuth+=360;
        float heading=azimuth;
        js(String.format(Locale.US,"window.onNativeHeading(%.2f)",heading));
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
    @Override public void onBackPressed() {
        web.evaluateJavascript("window.handleBack && window.handleBack()",result -> {
            if("true".equals(result))return;
            MainActivity.super.onBackPressed();
        });
    }
    @Override protected void onDestroy(){
        if(locations!=null && locationListener!=null)locations.removeUpdates(locationListener);
        if(web!=null){web.destroy();web=null;}
        super.onDestroy();
    }
}
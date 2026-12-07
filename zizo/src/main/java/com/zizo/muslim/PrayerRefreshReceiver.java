package com.zizo.muslim;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Locale;

public class PrayerRefreshReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent) {
        final PendingResult pending=goAsync();
        new Thread(()->{
            try { refresh(context); }
            catch(Exception ignored) { PrayerScheduler.restore(context); }
            finally { pending.finish(); }
        }).start();
    }
    public static void plan(Context context){
        AlarmManager alarm=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);
        Intent i=new Intent(context,PrayerRefreshReceiver.class).setAction("com.zizo.muslim.REFRESH_DAILY");
        PendingIntent pi=PendingIntent.getBroadcast(context,7001,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Calendar when=Calendar.getInstance();
        when.set(Calendar.HOUR_OF_DAY,2);when.set(Calendar.MINUTE,13);when.set(Calendar.SECOND,0);when.set(Calendar.MILLISECOND,0);
        if(when.getTimeInMillis()<System.currentTimeMillis()+60000)when.add(Calendar.DAY_OF_YEAR,1);
        try{if(Build.VERSION.SDK_INT>=23)alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when.getTimeInMillis(),pi);
            else alarm.set(AlarmManager.RTC_WAKEUP,when.getTimeInMillis(),pi);
        }catch(Exception ignored){}
    }
    static JSONObject retrieve(double lat,double lon,String method,Calendar d) throws Exception{
        String date=String.format(Locale.US,"%02d-%02d-%04d",d.get(Calendar.DAY_OF_MONTH),d.get(Calendar.MONTH)+1,d.get(Calendar.YEAR));
        String endpoint=String.format(Locale.US,"https://api.aladhan.com/v1/timings/%s?latitude=%.7f&longitude=%.7f&method=%s",date,lat,lon,method);
        HttpURLConnection conn=(HttpURLConnection)new URL(endpoint).openConnection();
        conn.setConnectTimeout(4500);conn.setReadTimeout(5000);
        try{
            if(conn.getResponseCode()!=200)throw new Exception("Could not refresh prayer times");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] buf=new byte[4096];int n;
            try(InputStream in=conn.getInputStream()){
                while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>120000)throw new Exception("Unexpected response");}
            }
            JSONObject obj=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            return obj.getJSONObject("data").getJSONObject("timings");
        }finally{conn.disconnect();}
    }
    private static void refresh(Context context) throws Exception{
        String original=context.getSharedPreferences(PrayerScheduler.PREFS,Context.MODE_PRIVATE).getString(PrayerScheduler.DATA,null);
        if(original==null)return;
        JSONObject p=new JSONObject(original);
        double lat=p.optDouble("lat",31.0409),lon=p.optDouble("lon",31.3785);
        String method=p.optString("method","5");
        Calendar today=Calendar.getInstance();
        JSONObject times=retrieve(lat,lon,method,today);
        Calendar tomorrow=Calendar.getInstance();tomorrow.add(Calendar.DATE,1);
        JSONObject next;
        try{next=retrieve(lat,lon,method,tomorrow);}catch(Exception e){next=times;}
        p.put("date",String.format(Locale.US,"%04d-%02d-%02d",today.get(Calendar.YEAR),today.get(Calendar.MONTH)+1,today.get(Calendar.DAY_OF_MONTH)));
        p.put("times",times);p.put("tomorrow",next);
        PrayerScheduler.saveAndSchedule(context,p);
    }
}
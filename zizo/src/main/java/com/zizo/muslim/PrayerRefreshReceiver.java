package com.zizo.muslim;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import org.json.JSONObject;
import org.json.JSONArray;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Daily renewal of AlAdhan monthly-calendar cache without needing the app open.
 * Seven future days remain scheduled locally even if the network is unavailable
 * for a day or the daily refresh is delayed by Doze.
 */
public final class PrayerRefreshReceiver extends BroadcastReceiver {
    private static final int ID=7001;
    @Override public void onReceive(Context ctx,Intent intent){
        final PendingResult pending=goAsync();
        new Thread(()->{
            try{refresh(ctx);}
            catch(Exception ignored){PrayerScheduler.restore(ctx);}
            finally{pending.finish();}
        },"RihlatPrayerRefresh").start();
    }
    public static void plan(Context ctx){
        AlarmManager alarm=(AlarmManager)ctx.getSystemService(Context.ALARM_SERVICE);
        Intent i=new Intent(ctx,PrayerRefreshReceiver.class).setAction("com.zizo.muslim.REFRESH_DAILY");
        PendingIntent pi=PendingIntent.getBroadcast(ctx,ID,i,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Calendar when=Calendar.getInstance();
        when.set(Calendar.HOUR_OF_DAY,2);when.set(Calendar.MINUTE,13);
        when.set(Calendar.SECOND,0);when.set(Calendar.MILLISECOND,0);
        if(when.getTimeInMillis()<=System.currentTimeMillis()+60000)when.add(Calendar.DATE,1);
        try{
            if(Build.VERSION.SDK_INT>=23)
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when.getTimeInMillis(),pi);
            else alarm.set(AlarmManager.RTC_WAKEUP,when.getTimeInMillis(),pi);
        }catch(Exception ignored){}
    }
    private static JSONObject fetchMonth(double lat,double lon,String method,int year,int month)throws Exception{
        String endpoint=String.format(Locale.US,
            "https://api.aladhan.com/v1/calendar/%d/%d?latitude=%.7f&longitude=%.7f&method=%s",
            year,month,lat,lon,method);
        HttpURLConnection conn=(HttpURLConnection)new URL(endpoint).openConnection();
        conn.setConnectTimeout(2800);conn.setReadTimeout(3700);
        try{
            if(conn.getResponseCode()!=200)throw new Exception("Prayer API HTTP "+conn.getResponseCode());
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] buf=new byte[8192];int n;
            try(InputStream in=conn.getInputStream()){
                while((n=in.read(buf))!=-1){
                    out.write(buf,0,n);
                    if(out.size()>700000)throw new Exception("Prayer calendar exceeds size limit");
                }
            }
            JSONObject root=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            JSONArray days=root.getJSONArray("data");
            JSONObject result=new JSONObject(),calendar=new JSONObject();
            String tz="";
            for(int i=0;i<days.length();i++){
                JSONObject record=days.getJSONObject(i);
                JSONObject gregorian=record.getJSONObject("date").getJSONObject("gregorian");
                String[] parts=gregorian.getString("date").split("-");
                if(parts.length!=3)continue;
                String dayKey=parts[2]+"-"+parts[1]+"-"+parts[0];
                if(!dayKey.matches("\\d{4}-\\d{2}-\\d{2}"))continue;
                JSONObject times=record.getJSONObject("timings");
                if(times.has("Fajr")&&times.has("Dhuhr")&&times.has("Asr")&&
                   times.has("Maghrib")&&times.has("Isha"))calendar.put(dayKey,times);
                if(tz.isEmpty())tz=record.optJSONObject("meta")==null?""
                    :record.getJSONObject("meta").optString("timezone","");
            }
            if(calendar.length()<25)throw new Exception("Partial prayer-calendar download");
            result.put("calendar",calendar);
            result.put("timezone",tz);
            return result;
        }finally{conn.disconnect();}
    }
    private static String dayKey(Calendar d){
        SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
        format.setTimeZone(d.getTimeZone());
        return format.format(d.getTime());
    }
    private static void refresh(Context ctx)throws Exception{
        String old=ctx.getSharedPreferences(PrayerScheduler.PREFS,Context.MODE_PRIVATE)
            .getString(PrayerScheduler.DATA,null);
        if(old==null){PrayerScheduler.restore(ctx);return;}
        JSONObject p=new JSONObject(old);
        double lat=p.optDouble("lat",31.0409),lon=p.optDouble("lon",31.3785);
        String method=p.optString("method","5");
        if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180)
            throw new Exception("Invalid saved location");
        if(!method.matches("\\d{1,2}"))method="5";
        Calendar today=Calendar.getInstance();
        JSONObject calendar=p.optJSONObject("calendar");
        if(calendar==null)calendar=new JSONObject();
        boolean fresh=false;
        try{
            JSONObject month=fetchMonth(lat,lon,method,
                today.get(Calendar.YEAR),today.get(Calendar.MONTH)+1);
            JSONObject days=month.getJSONObject("calendar");
            for(java.util.Iterator<String> it=days.keys();it.hasNext();){
                String day=it.next();calendar.put(day,days.getJSONObject(day));
            }
            if(!month.optString("timezone","").isEmpty())
                p.put("timezone",month.getString("timezone"));
            fresh=true;
        }catch(Exception ignored){}
        Calendar last=(Calendar)today.clone();last.add(Calendar.DATE,PrayerScheduler.DAYS_AHEAD-1);
        if(last.get(Calendar.YEAR)!=today.get(Calendar.YEAR) ||
           last.get(Calendar.MONTH)!=today.get(Calendar.MONTH)){
            try{
                JSONObject following=fetchMonth(lat,lon,method,last.get(Calendar.YEAR),last.get(Calendar.MONTH)+1);
                JSONObject days=following.getJSONObject("calendar");
                for(java.util.Iterator<String> it=days.keys();it.hasNext();){
                    String date=it.next();calendar.put(date,days.getJSONObject(date));
                }
                fresh=true;
            }catch(Exception ignored){}
        }
        if(!fresh && calendar.length()==0)throw new Exception("No current calendar or cache");
        // Keep only up to 45 days of keys in the cache, avoiding unbounded growth.
        JSONObject trimmed=new JSONObject();
        Calendar min=(Calendar)today.clone();min.add(Calendar.DATE,-1);
        Calendar max=(Calendar)today.clone();max.add(Calendar.DATE,45);
        String lower=dayKey(min),upper=dayKey(max);
        for(java.util.Iterator<String> it=calendar.keys();it.hasNext();){
            String date=it.next();
            if(date.compareTo(lower)>=0&&date.compareTo(upper)<=0)
                trimmed.put(date,calendar.getJSONObject(date));
        }
        today.setTimeZone(TimeZone.getDefault());
        Calendar tomorrow=(Calendar)today.clone();tomorrow.add(Calendar.DATE,1);
        String keyToday=dayKey(today),keyTomorrow=dayKey(tomorrow);
        JSONObject nowTimes=trimmed.optJSONObject(keyToday),nextTimes=trimmed.optJSONObject(keyTomorrow);
        if(nowTimes!=null){p.put("date",keyToday);p.put("times",nowTimes);}
        if(nextTimes!=null)p.put("tomorrow",nextTimes);
        p.put("calendar",trimmed);
        PrayerScheduler.saveAndSchedule(ctx,p);
    }
}

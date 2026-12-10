package com.zizo.muslim;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Keeps prayer completion recorded from the adhan lock-screen UI in app-private storage. */
public final class PrayerCompletionStore {
    private static final String PREFS="rihlat_completed_prayers_v34";
    private PrayerCompletionStore(){}
    public static String dayKey(long epoch,String timezone) {
        SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
        if(timezone!=null&&!timezone.trim().isEmpty())format.setTimeZone(TimeZone.getTimeZone(timezone));
        return format.format(new Date(epoch>0?epoch:System.currentTimeMillis()));
    }
    public static boolean isPrayerKey(String key) {
        if(key==null)return false;
        for(String allowed:PrayerScheduler.KEYS)if(allowed.equals(key))return true;
        return false;
    }
    public static void mark(Context ctx,String key,long when,String timezone) {
        if(!isPrayerKey(key))return;
        ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit()
            .putBoolean(dayKey(when,timezone)+":"+key,true).apply();
    }
    public static void setToday(Context ctx,String key,boolean done) {
        if(!isPrayerKey(key))return;
        ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit()
            .putBoolean(dayKey(System.currentTimeMillis(),null)+":"+key,done).apply();
    }
    public static boolean isDone(Context ctx,String key,long when,String timezone) {
        if(!isPrayerKey(key))return false;
        SharedPreferences p=ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        return p.getBoolean(dayKey(when,timezone)+":"+key,false);
    }
    public static String todayJson(Context ctx) {
        String day=dayKey(System.currentTimeMillis(),null);
        JSONObject result=new JSONObject(),items=new JSONObject();
        SharedPreferences data=ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        try{
            for(String key:PrayerScheduler.KEYS)
                if(data.getBoolean(day+":"+key,false))items.put(key,true);
            result.put("date",day);result.put("items",items);
        }catch(Exception ignored){}
        return result.toString();
    }
}
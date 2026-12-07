package com.zizo.muslim;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class PrayerScheduler {
    static final String PREFS="prayer_schedule_v2", DATA="data";
    static final String[] KEYS={"Fajr","Dhuhr","Asr","Maghrib","Isha"};
    static final String[] NAMES={"الفجر","الظهر","العصر","المغرب","العشاء"};
    static final String CH_ADHAN="prayer_silent_v2",CH_TONE="prayer_tone_v2",CH_VIBRATE="prayer_vibrate_v2";
    static final int ID_OFFSET=1000;
    static void createChannels(Context ctx) {
        if(Build.VERSION.SDK_INT<26)return;
        NotificationManager nm=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel silent=new NotificationChannel(CH_ADHAN,"الأذان — تشغيل كامل",NotificationManager.IMPORTANCE_HIGH);
        silent.setDescription("يبدأ الأذان الكامل مع إشعار يمكن إيقافه");
        silent.setSound(null,null);
        silent.enableVibration(false);
        nm.createNotificationChannel(silent);
        NotificationChannel tone=new NotificationChannel(CH_TONE,"رنّة مواقيت الصلاة",NotificationManager.IMPORTANCE_HIGH);
        tone.setDescription("تنبيه الصلاة بنغمة الجهاز");
        tone.enableVibration(true);nm.createNotificationChannel(tone);
        NotificationChannel vibe=new NotificationChannel(CH_VIBRATE,"تنبيه صلاة بالاهتزاز",NotificationManager.IMPORTANCE_HIGH);
        vibe.setSound(null,null);vibe.enableVibration(true);nm.createNotificationChannel(vibe);
    }
    static boolean hasSavedSchedule(Context ctx){return ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).contains(DATA);}
    static String saveAndSchedule(Context ctx,JSONObject payload){
        ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString(DATA,payload.toString()).apply();
        return schedule(ctx,payload);
    }
    static void restore(Context ctx){
        try{
            String str=ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(DATA,null);
            if(str!=null)schedule(ctx,new JSONObject(str));
        }catch(Exception ignored){}
    }
    static boolean hasExactPermission(Context ctx){
        if(Build.VERSION.SDK_INT>=31){AlarmManager a=(AlarmManager)ctx.getSystemService(Context.ALARM_SERVICE);return a.canScheduleExactAlarms();}
        return true;
    }
    static String schedule(Context ctx,JSONObject payload){
        AlarmManager alarm=(AlarmManager)ctx.getSystemService(Context.ALARM_SERVICE);
        createChannels(ctx);
        PrayerRefreshReceiver.plan(ctx);
        boolean enabled=payload.optBoolean("enabled",true);
        JSONObject today=payload.optJSONObject("times"),tomorrow=payload.optJSONObject("tomorrow"),modes=payload.optJSONObject("modes");
        int scheduled=0;
        for(int d=0;d<2;d++)for(int i=0;i<KEYS.length;i++){
            int id=ID_OFFSET+d*10+i;
            Intent intent=new Intent(ctx,PrayerAlarmReceiver.class);
            intent.setAction("com.zizo.muslim.PRAYER_"+id);
            intent.putExtra("prayer",NAMES[i]);
            intent.putExtra("prayerKey",KEYS[i]);
            intent.putExtra("dateOffset",d);
            String mode=modes!=null?modes.optString(KEYS[i],"adhan"):"adhan";
            intent.putExtra("mode",mode);
            PendingIntent pi=PendingIntent.getBroadcast(ctx,id,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            alarm.cancel(pi);
            if(!enabled||mode.equals("off"))continue;
            JSONObject timings=(d==0||tomorrow==null)?today:tomorrow;
            if(timings==null)continue;
            String time=timings.optString(KEYS[i],"");
            String[] fragments=time.split(":");
            if(fragments.length<2)continue;
            try{
                Calendar when=Calendar.getInstance();
                when.add(Calendar.DAY_OF_MONTH,d);
                when.set(Calendar.HOUR_OF_DAY,Integer.parseInt(fragments[0].replaceAll("[^0-9]","")));
                when.set(Calendar.MINUTE,Integer.parseInt(fragments[1].replaceAll("[^0-9]","")));
                when.set(Calendar.SECOND,0);when.set(Calendar.MILLISECOND,0);
                if(when.getTimeInMillis()<=System.currentTimeMillis()+1000)continue;
                if(Build.VERSION.SDK_INT>=23){
                    if(hasExactPermission(ctx))alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when.getTimeInMillis(),pi);
                    else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when.getTimeInMillis(),pi);
                }else alarm.setExact(AlarmManager.RTC_WAKEUP,when.getTimeInMillis(),pi);
                scheduled++;
            }catch(Exception ignored){}
        }
        return "تمت جدولة "+scheduled+" تنبيهات خلال اليومين القادمين"+(hasExactPermission(ctx)?" بدقة المنبه":" (قد تتأخر دون إذن التنبيه الدقيق)");
    }
}
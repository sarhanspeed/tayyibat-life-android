package com.zizo.muslim;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import org.json.JSONObject;
import java.util.Calendar;

/**
 * A single source of truth for active prayer and one-hour-before alarms.
 * Inactive prayers never generate pre-prayer reminders. Two days are scheduled,
 * and PrayerRefreshReceiver refreshes exact times daily.
 */
public final class PrayerScheduler {
    static final String PREFS="prayer_schedule_v2", DATA="data";
    static final String[] KEYS={"Fajr","Dhuhr","Asr","Maghrib","Isha"};
    static final String[] NAMES={"الفجر","الظهر","العصر","المغرب","العشاء"};
    static final String CH_ADHAN="prayer_silent_v2",CH_TONE="prayer_tone_v2",CH_VIBRATE="prayer_vibrate_v2";
    static final String CH_PRE="prayer_pre_one_hour_v32";
    static final String CH_DHIKR="daily_hisn_reminder_v32";
    static final int ID_OFFSET=1000, BEFORE_OFFSET=2000;

    private PrayerScheduler(){}
    static void createChannels(Context ctx){
        if(Build.VERSION.SDK_INT<26)return;
        NotificationManager manager=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel silent=new NotificationChannel(CH_ADHAN,"الأذان الكامل",NotificationManager.IMPORTANCE_HIGH);
        silent.setSound(null,null);silent.enableVibration(false);
        manager.createNotificationChannel(silent);
        NotificationChannel tone=new NotificationChannel(CH_TONE,"رنّة مواقيت الصلاة",NotificationManager.IMPORTANCE_HIGH);
        tone.enableVibration(true);manager.createNotificationChannel(tone);
        NotificationChannel vibrate=new NotificationChannel(CH_VIBRATE,"تنبيه الصلاة بالاهتزاز",NotificationManager.IMPORTANCE_HIGH);
        vibrate.setSound(null,null);vibrate.enableVibration(true);manager.createNotificationChannel(vibrate);
        NotificationChannel before=new NotificationChannel(CH_PRE,"التذكير قبل الصلاة بساعة",NotificationManager.IMPORTANCE_DEFAULT);
        manager.createNotificationChannel(before);
        NotificationChannel daily=new NotificationChannel(CH_DHIKR,"أذكار حصن المسلم اليومية",NotificationManager.IMPORTANCE_DEFAULT);
        manager.createNotificationChannel(daily);
    }
    static boolean hasSavedSchedule(Context ctx){
        return ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).contains(DATA);
    }
    static boolean hasExactPermission(Context ctx){
        if(Build.VERSION.SDK_INT>=31){
            AlarmManager a=(AlarmManager)ctx.getSystemService(Context.ALARM_SERVICE);
            return a.canScheduleExactAlarms();
        }
        return true;
    }
    static String saveAndSchedule(Context ctx,JSONObject payload){
        ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString(DATA,payload.toString()).apply();
        return schedule(ctx,payload);
    }
    static void restore(Context ctx){
        try{
            String saved=ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(DATA,null);
            if(saved!=null)schedule(ctx,new JSONObject(saved));
            else DailyReminderReceiver.plan(ctx,true);
        }catch(Exception ignored){DailyReminderReceiver.plan(ctx,true);}
    }
    static void setAlarm(Context ctx,AlarmManager manager,long when,PendingIntent intent,boolean precise){
        if(Build.VERSION.SDK_INT>=23){
            if(precise && hasExactPermission(ctx)){
                try{manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,intent);return;}
                catch(SecurityException ignored){/* Permission may have just been revoked. */}
            }
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,intent);
        }else {
            if(precise)manager.setExact(AlarmManager.RTC_WAKEUP,when,intent);
            else manager.set(AlarmManager.RTC_WAKEUP,when,intent);
        }
    }
    private static PendingIntent getBroadcast(Context ctx,int id,String kind,String prayer,String mode){
        Intent intent=new Intent(ctx,PrayerAlarmReceiver.class);
        intent.setAction("com.zizo.muslim.PRAYER_"+kind+"_"+id);
        intent.putExtra("kind",kind);
        intent.putExtra("prayer",prayer);
        intent.putExtra("mode",mode);
        return PendingIntent.getBroadcast(ctx,id,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    static String schedule(Context ctx,JSONObject payload){
        AlarmManager alarm=(AlarmManager)ctx.getSystemService(Context.ALARM_SERVICE);
        createChannels(ctx);
        PrayerRefreshReceiver.plan(ctx);
        boolean enabled=payload.optBoolean("enabled",true);
        boolean prePrayerEnabled=payload.optBoolean("prePrayerEnabled",true);
        boolean dailyEnabled=payload.optBoolean("dailyDhikrEnabled",true);
        DailyReminderReceiver.plan(ctx,enabled&&dailyEnabled);
        JSONObject today=payload.optJSONObject("times");
        JSONObject tomorrow=payload.optJSONObject("tomorrow");
        JSONObject modes=payload.optJSONObject("modes");
        int scheduled=0;
        long now=System.currentTimeMillis();
        for(int day=0;day<2;day++)for(int i=0;i<KEYS.length;i++){
            String mode=modes==null?"adhan":modes.optString(KEYS[i],"adhan");
            int mainId=ID_OFFSET+day*10+i;
            int beforeId=BEFORE_OFFSET+day*10+i;
            PendingIntent main=getBroadcast(ctx,mainId,"prayer",NAMES[i],mode);
            PendingIntent before=getBroadcast(ctx,beforeId,"before",NAMES[i],mode);
            alarm.cancel(main);alarm.cancel(before);
            if(!enabled||"off".equals(mode))continue;
            JSONObject timings=day==0?today:tomorrow;
            if(timings==null)continue;
            String raw=timings.optString(KEYS[i],"");
            String[] parts=raw.split(":");
            if(parts.length<2)continue;
            try{
                int hour=Integer.parseInt(parts[0].replaceAll("[^0-9]",""));
                int minute=Integer.parseInt(parts[1].replaceAll("[^0-9]",""));
                if(hour<0||hour>23||minute<0||minute>59)continue;
                Calendar date=Calendar.getInstance();
                date.add(Calendar.DATE,day);
                date.set(Calendar.HOUR_OF_DAY,hour);
                date.set(Calendar.MINUTE,minute);
                date.set(Calendar.SECOND,0);date.set(Calendar.MILLISECOND,0);
                long at=date.getTimeInMillis();
                if(at>now+1000){setAlarm(ctx,alarm,at,main,true);scheduled++;}
                long ahead=at-60L*60*1000;
                if(prePrayerEnabled&&ahead>now+1000){setAlarm(ctx,alarm,ahead,before,true);scheduled++;}
            }catch(Exception ignored){}
        }
        return "تمت جدولة "+scheduled+" إشعارات صلاة/تذكير خلال يومين"
               +(dailyEnabled&&enabled?"، بالإضافة لذكر يومي الساعة 8:15":"")
               +(hasExactPermission(ctx)?" (تنبيهات دقيقة)":" (قد تتأخر قليلًا وفق إعدادات الهاتف)");
    }
}

package com.zizo.muslim;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Schedule the next seven days from locally cached AlAdhan calendar values.
 * On Android 12+, exact time requires the user's special alarm permission.
 * Selected adhan prayers are treated as user-visible alarm-clock events;
 * if exact permission is denied, inexact idle-allowed fallback is used.
 * The app does not rely on a WebView remaining alive.
 */
public final class PrayerScheduler {
    static final String PREFS="prayer_schedule_v2", DATA="data";
    static final String[] KEYS={"Fajr","Dhuhr","Asr","Maghrib","Isha"};
    static final String[] NAMES={"الفجر","الظهر","العصر","المغرب","العشاء"};
    static final String CH_ADHAN="prayer_silent_v2",CH_TONE="prayer_tone_v2",CH_VIBRATE="prayer_vibrate_v2";
    static final String CH_PRE="prayer_pre_one_hour_v32";
    static final String CH_DHIKR="daily_hisn_reminder_v32";
    static final int ID_OFFSET=1000, BEFORE_OFFSET=2000;
    static final int DAYS_AHEAD=7;
    private PrayerScheduler(){}

    static void createChannels(Context ctx){
        if(Build.VERSION.SDK_INT<26)return;
        NotificationManager manager=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel silent=new NotificationChannel(CH_ADHAN,"الأذان الكامل",NotificationManager.IMPORTANCE_HIGH);
        silent.setSound(null,null);silent.enableVibration(false);manager.createNotificationChannel(silent);
        NotificationChannel tone=new NotificationChannel(CH_TONE,"رنّة مواقيت الصلاة",NotificationManager.IMPORTANCE_HIGH);
        tone.enableVibration(true);manager.createNotificationChannel(tone);
        NotificationChannel vibrate=new NotificationChannel(CH_VIBRATE,"تنبيه الصلاة بالاهتزاز",NotificationManager.IMPORTANCE_HIGH);
        vibrate.setSound(null,null);vibrate.enableVibration(true);manager.createNotificationChannel(vibrate);
        NotificationChannel before=new NotificationChannel(CH_PRE,"التذكير قبل الصلاة بساعة",NotificationManager.IMPORTANCE_DEFAULT);
        manager.createNotificationChannel(before);
        NotificationChannel daily=new NotificationChannel(CH_DHIKR,"أذكار حصن المسلم اليومية",NotificationManager.IMPORTANCE_DEFAULT);
        manager.createNotificationChannel(daily);
        AdhanAlertManager.createChannel(ctx);
    }
    static boolean hasSavedSchedule(Context ctx){
        return ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).contains(DATA);
    }
    static boolean hasExactPermission(Context ctx){
        if(Build.VERSION.SDK_INT>=31){
            AlarmManager alarm=(AlarmManager)ctx.getSystemService(Context.ALARM_SERVICE);
            return alarm.canScheduleExactAlarms();
        }
        return true;
    }
    static String saveAndSchedule(Context ctx,JSONObject payload){
        ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString(DATA,payload.toString()).apply();
        return schedule(ctx,payload);
    }
    static void restore(Context ctx){
        try{
            String raw=ctx.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(DATA,null);
            if(raw!=null)schedule(ctx,new JSONObject(raw));
            else DailyReminderReceiver.restore(ctx);
        }catch(Exception ignored){DailyReminderReceiver.restore(ctx);}
    }
    static void setAlarm(Context ctx,AlarmManager manager,long when,PendingIntent intent,boolean precise){
        setAlarm(ctx,manager,when,intent,precise,false,null);
    }
    static void setAlarm(Context ctx,AlarmManager manager,long when,PendingIntent intent,
                         boolean precise,boolean alarmClock,PendingIntent showIntent){
        if(Build.VERSION.SDK_INT>=23){
            if(precise && hasExactPermission(ctx)){
                try{
                    if(alarmClock&&showIntent!=null)
                        manager.setAlarmClock(new AlarmManager.AlarmClockInfo(when,showIntent),intent);
                    else manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,intent);
                    return;
                }catch(SecurityException ignored){/* Permission may have been revoked in Settings. */}
            }
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,intent);
        }else{
            if(precise)manager.setExact(AlarmManager.RTC_WAKEUP,when,intent);
            else manager.set(AlarmManager.RTC_WAKEUP,when,intent);
        }
    }
    private static PendingIntent event(Context ctx,int requestId,String kind,String key,String mode,
                                       long when,String city,String timezone){
        Intent i=new Intent(ctx,PrayerAlarmReceiver.class);
        i.setAction("com.zizo.muslim.ALARM_"+kind+"_"+requestId);
        i.putExtra("kind",kind);
        i.putExtra("prayer_key",key);
        i.putExtra("prayer",NAMES[indexOfKey(key)]);
        i.putExtra("mode",mode);
        i.putExtra("scheduled_at",when);
        i.putExtra("city",city);
        i.putExtra("timezone",timezone);
        return PendingIntent.getBroadcast(ctx,requestId,i,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private static int indexOfKey(String key) {
        for(int i=0;i<KEYS.length;i++)if(KEYS[i].equals(key))return i;
        return 0;
    }
    private static String dateString(Calendar calendar){
        SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
        f.setTimeZone(calendar.getTimeZone());return f.format(calendar.getTime());
    }
    private static TimeZone getZone(JSONObject payload){
        String name=payload.optString("timezone","");
        if(!name.contains("/")&&!"UTC".equals(name))return TimeZone.getDefault();
        TimeZone zone=TimeZone.getTimeZone(name);
        if("GMT".equals(zone.getID())&&!"GMT".equalsIgnoreCase(name))return TimeZone.getDefault();
        return zone;
    }
    private static long eventMillis(Calendar date,String value){
        if(value==null)return 0;
        String[] parts=value.split(":");
        if(parts.length<2)return 0;
        try{
            String hours=parts[0].replaceAll("[^0-9]","");
            String minutes=parts[1].replaceAll("[^0-9]","");
            if(hours.length()==0||minutes.length()==0)return 0;
            int h=Integer.parseInt(hours),m=Integer.parseInt(minutes);
            if(h>23||m>59)return 0;
            Calendar at=(Calendar)date.clone();
            at.set(Calendar.HOUR_OF_DAY,h);at.set(Calendar.MINUTE,m);
            at.set(Calendar.SECOND,0);at.set(Calendar.MILLISECOND,0);
            return at.getTimeInMillis();
        }catch(Exception ignored){return 0;}
    }
    static String schedule(Context ctx,JSONObject payload){
        AlarmManager alarm=(AlarmManager)ctx.getSystemService(Context.ALARM_SERVICE);
        createChannels(ctx);
        PrayerRefreshReceiver.plan(ctx);
        boolean enabled=payload.optBoolean("enabled",true);
        boolean early=payload.optBoolean("prePrayerEnabled",true);
        boolean daily=payload.optBoolean("dailyDhikrEnabled",true);
        DailyReminderReceiver.plan(ctx,enabled&&daily);
        JSONObject first=payload.optJSONObject("times");
        JSONObject second=payload.optJSONObject("tomorrow");
        JSONObject calendar=payload.optJSONObject("calendar");
        JSONObject modes=payload.optJSONObject("modes");
        String anchor=payload.optString("date","");
        String city=payload.optString("city","موقع الصلاة");
        String timezone=payload.optString("timezone","");
        TimeZone zone=getZone(payload);
        Calendar start=Calendar.getInstance(zone);
        start.set(Calendar.HOUR_OF_DAY,0);start.set(Calendar.MINUTE,0);
        start.set(Calendar.SECOND,0);start.set(Calendar.MILLISECOND,0);
        Calendar following=(Calendar)start.clone();
        // Initial day-1 payload is anchored to the date on which API provided it,
        // never to today's device clock when the user reboots days later.
        String nextAnchor="";
        try{
            SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
            format.setLenient(false);format.setTimeZone(zone);
            Date d=format.parse(anchor);
            if(d!=null){
                Calendar day=Calendar.getInstance(zone);day.setTime(d);day.add(Calendar.DATE,1);
                nextAnchor=dateString(day);
            }
        }catch(Exception ignored){}
        int scheduled=0,withoutTimes=0;
        long now=System.currentTimeMillis();
        for(int day=0;day<DAYS_AHEAD;day++){
            Calendar actual=(Calendar)start.clone();actual.add(Calendar.DATE,day);
            String dayKey=dateString(actual);
            JSONObject times=calendar==null?null:calendar.optJSONObject(dayKey);
            if(times==null&&dayKey.equals(anchor))times=first;
            if(times==null&&dayKey.equals(nextAnchor))times=second;
            if(times==null)withoutTimes++;
            for(int i=0;i<KEYS.length;i++){
                String key=KEYS[i],mode=modes==null?"adhan":modes.optString(key,"adhan");
                if(!("adhan".equals(mode)||"tone".equals(mode)||"vibrate".equals(mode)||"off".equals(mode)))mode="off";
                int mainId=ID_OFFSET+day*10+i,beforeId=BEFORE_OFFSET+day*10+i;
                long when=times==null?0:eventMillis(actual,times.optString(key,""));
                PendingIntent main=event(ctx,mainId,"prayer",key,mode,when,city,timezone);
                PendingIntent before=event(ctx,beforeId,"before",key,mode,when,city,timezone);
                alarm.cancel(main);alarm.cancel(before);
                if(!enabled||"off".equals(mode)||when<=0)continue;
                if(when>now+1000){
                    // Tapping Android's upcoming-alarm indicator opens the normal
                    // application, not the "adhan is happening now" screen early.
                    Intent openApp=new Intent(ctx,RihlatMainActivity.class);
                    openApp.setAction("com.zizo.muslim.VIEW_UPCOMING_ALARM_"+mainId);
                    PendingIntent show=PendingIntent.getActivity(ctx,mainId+4000,openApp,
                        PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                    setAlarm(ctx,alarm,when,main,true,"adhan".equals(mode),show);
                    scheduled++;
                }
                long ahead=when-60L*60*1000;
                if(early&&ahead>now+1000){
                    setAlarm(ctx,alarm,ahead,before,true);
                    scheduled++;
                }
            }
        }
        String result="تمت جدولة "+scheduled+" تنبيهًا للصلاة/قبلها بساعة";
        if(daily&&enabled)result+=" + ذكر يومي عند 8:15";
        if(withoutTimes>0)result+="؛ تنقص مواقيت "+withoutTimes+" أيام، سيُحاول تحديثها تلقائيًا";
        if(!hasExactPermission(ctx))result+=". ⚠️ السماح بالمنبهات الدقيقة مطلوب لتجنب التأخير";
        return result;
    }
}

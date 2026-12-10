package com.zizo.muslim;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Native lock-screen-safe alarm UI. ONLY launched through Android's authorized
 * high-priority full-screen alarm notification or an explicit user tap.
 * Never attempts an unrestricted background startActivity().
 */
public final class AdhanAlertActivity extends Activity {
    private final int emerald=Color.rgb(7,59,46);
    private final int gold=Color.rgb(218,184,113);
    private final int cream=Color.rgb(252,249,239);
    private final int muted=Color.rgb(118,135,123);
    private final Locale arabic=new Locale("ar","EG");
    private boolean preview;
    private String prayerKey,timezone;
    private long scheduledTime;
    private TextView doneText;
    private Button markButton;

    private int dp(float n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private GradientDrawable fill(int color,float radius) {
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);g.setCornerRadius(dp(radius));return g;
    }
    private GradientDrawable outline(int color,float radius,int stroke){
        GradientDrawable g=fill(color,radius);
        g.setStroke(dp(1),stroke);return g;
    }
    private TextView label(String text,int sp,int color,boolean bold) {
        TextView t=new TextView(this);
        t.setText(text);t.setTextSize(sp);t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        t.setLineSpacing(dp(3),1.12f);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return t;
    }
    private void add(LinearLayout parent,View v,int top,int bottom) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(top);p.bottomMargin=dp(bottom);
        parent.addView(v,p);
    }
    private Button button(String text,int background,int foreground){
        Button b=new Button(this);
        b.setAllCaps(false);b.setText(text);b.setTextColor(foreground);
        b.setTextSize(18);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setGravity(Gravity.CENTER);b.setMinHeight(dp(60));
        b.setBackground(fill(background,18));
        b.setPadding(dp(12),dp(9),dp(12),dp(9));
        return b;
    }
    private String at(String pattern) {
        SimpleDateFormat format=new SimpleDateFormat(pattern,arabic);
        if(timezone!=null&&!timezone.isEmpty())format.setTimeZone(TimeZone.getTimeZone(timezone));
        return format.format(new Date(scheduledTime));
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if(Build.VERSION.SDK_INT>=27){
            setShowWhenLocked(true);setTurnScreenOn(true);
        }else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED|
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(emerald);
        getWindow().setNavigationBarColor(cream);
        Intent intent=getIntent();
        preview=intent.getBooleanExtra(AdhanAlertManager.EXTRA_PREVIEW,false);
        prayerKey=intent.getStringExtra(AdhanAlertManager.EXTRA_KEY);
        String prayer=intent.getStringExtra(AdhanAlertManager.EXTRA_PRAYER);
        if(prayer==null||prayer.trim().isEmpty())prayer="الصلاة";
        if(!PrayerCompletionStore.isPrayerKey(prayerKey))prayerKey=null;
        scheduledTime=intent.getLongExtra(AdhanAlertManager.EXTRA_WHEN,System.currentTimeMillis());
        if(scheduledTime<=0)scheduledTime=System.currentTimeMillis();
        String location=intent.getStringExtra(AdhanAlertManager.EXTRA_CITY);
        if(location==null||location.trim().isEmpty())location="موقع الصلاة الحالي";
        timezone=intent.getStringExtra(AdhanAlertManager.EXTRA_TIMEZONE);

        GradientDrawable background=new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{emerald,Color.rgb(11,89,65),Color.rgb(9,69,54)});
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        scroll.setBackground(background);
        LinearLayout outer=new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);outer.setGravity(Gravity.CENTER);
        outer.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        outer.setPadding(dp(22),dp(35),dp(22),dp(32));
        scroll.addView(outer,new ScrollView.LayoutParams(-1,-1));
        setContentView(scroll);

        add(outer,label("☪",62,gold,true),8,8);
        add(outer,label("رحلة المسلم",26,cream,true),0,4);
        add(outer,label(preview?"معاينة شاشة الأذان":"حان الآن وقت صلاة",17,Color.rgb(220,236,223),false),0,12);

        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(22),dp(26),dp(22),dp(24));card.setGravity(Gravity.CENTER);
        card.setBackground(outline(cream,30,gold));card.setElevation(dp(9));
        LinearLayout.LayoutParams cardParams=new LinearLayout.LayoutParams(-1,-2);
        cardParams.topMargin=dp(15);cardParams.bottomMargin=dp(16);
        outer.addView(card,cardParams);
        add(card,label("🕌  صلاة "+prayer,31,emerald,true),0,6);
        add(card,label(at("hh:mm a"),40,emerald,true),2,18);
        View rule=new View(this);rule.setBackgroundColor(Color.rgb(228,217,192));
        LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(1));
        line.topMargin=dp(4);line.bottomMargin=dp(12);card.addView(rule,line);
        add(card,label("📅  "+at("EEEE، d MMMM yyyy"),17,emerald,false),4,5);
        add(card,label("📍  "+location,17,emerald,false),1,10);
        doneText=label("",15,muted,false);
        add(card,doneText,6,3);

        markButton=button("✓  تم أداء الصلاة",emerald,cream);
        add(outer,markButton,9,8);
        boolean completed=prayerKey!=null&&!preview&&
            PrayerCompletionStore.isDone(this,prayerKey,scheduledTime,timezone);
        refreshMarked(completed);
        final String key=prayerKey;
        markButton.setOnClickListener(v->{
            if(preview||key==null)return;
            PrayerCompletionStore.mark(this,key,scheduledTime,timezone);
            refreshMarked(true);
            Intent stop=new Intent(this,AdhanService.class);
            stop.setAction(AdhanService.ACTION_STOP);
            try{startService(stop);}catch(Exception ignored){}
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE))
                .cancel(AdhanAlertManager.notificationId(key));
        });

        Button stop=button("🔕  إيقاف صوت الأذان",Color.rgb(221,232,224),emerald);
        add(outer,stop,4,8);
        stop.setOnClickListener(v->{
            Intent i=new Intent(this,AdhanService.class);i.setAction(AdhanService.ACTION_STOP);
            try{startService(i);}catch(Exception ignored){}
            stop.setText("✓  تم إيقاف صوت الأذان");stop.setEnabled(false);
        });
        Button home=button("فتح التطبيق",gold,emerald);
        add(outer,home,6,7);
        home.setOnClickListener(v->{
            Intent i=new Intent(this,RihlatMainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(i);finish();
        });
        Button close=button("إغلاق النافذة",Color.rgb(221,232,224),emerald);
        add(outer,close,4,6);
        close.setOnClickListener(v->finish());
        add(outer,label("«إن الصلاة كانت على المؤمنين كتابًا موقوتًا»",14,Color.rgb(217,229,214),false),18,6);
    }
    private void refreshMarked(boolean marked) {
        if(preview){markButton.setEnabled(false);markButton.setText("معاينة فقط • لا يتم حفظ الصلاة");doneText.setText("تجربة العرض بدون تغيير سجل الصلاة");return;}
        if(prayerKey==null){markButton.setEnabled(false);doneText.setText("اسم الفرض غير محدد");return;}
        markButton.setEnabled(!marked);
        markButton.setText(marked?"✓  تم تسجيل الصلاة بنجاح":"✓  تم أداء الصلاة");
        doneText.setText(marked?"بارك الله فيك، تمت إضافة الفرض إلى سجل اليوم.":"اضغط للتسجيل بعد أداء الفرض");
    }
}

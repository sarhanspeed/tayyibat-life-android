package com.zizo.muslim;

import android.content.Context;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Surface;
import android.view.WindowManager;

/**
 * Accurate true-north heading when the device has geomagnetic orientation hardware.
 * Rotation vector -> geomagnetic rotation vector -> accelerometer/magnetometer,
 * with gyro-assisted smoothing on the final fallback. Never fabricates a heading
 * from GPS coordinates when the device lacks a compass sensor.
 */
public final class QiblaSensorEngine implements SensorEventListener {
    public interface Listener {
        void onHeading(double heading);
        void onCalibration(String state);
        void onStatus(String code, String details);
    }

    private static final int MODE_NONE=0,MODE_ROTATION=1,MODE_GEOMAGNETIC=2,MODE_FALLBACK=3;
    private final SensorManager sensorManager;
    private final WindowManager windowManager;
    private final Listener listener;
    private final Sensor rotationVector, geomagneticRotation, magneticField, acceleration, gyro;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final float[] gravity=new float[3], magnet=new float[3];
    private boolean hasGravity=false,hasMagnetic=false,running=false;
    private int mode=MODE_NONE,accuracy=SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM,cycle=0;
    private long previousGyroTime=0,lastCallback=0,lastMeasurement=0;
    private double heading=Double.NaN,declination=0;
    private String status="waiting",statusDetails="",quality="medium";

    private static double mod360(double a){return (a%360+360)%360;}
    private static double shortDelta(double a,double b){return ((a-b+540)%360)-180;}

    public QiblaSensorEngine(Context context,Listener callback){
        this.listener=callback;
        sensorManager=(SensorManager)context.getSystemService(Context.SENSOR_SERVICE);
        windowManager=(WindowManager)context.getSystemService(Context.WINDOW_SERVICE);
        rotationVector=sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        geomagneticRotation=sensorManager.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR);
        magneticField=sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        acceleration=sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        gyro=sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        setLocation(31.0409,31.3785);
    }

    public void setLocation(double lat,double lon){
        if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180)return;
        declination=new GeomagneticField((float)lat,(float)lon,0f,System.currentTimeMillis()).getDeclination();
    }
    public void reportStatus(){listener.onStatus(status,statusDetails);listener.onCalibration(quality);}
    private void report(String code,String detail){
        status=code;statusDetails=detail;listener.onStatus(code,detail);
    }
    private void quality(String value){
        if(!value.equals(quality)){quality=value;listener.onCalibration(value);}
    }

    public void start(){
        if(running){reportStatus();return;}
        running=true;cycle++;heading=Double.NaN;previousGyroTime=0;lastMeasurement=0;
        hasGravity=false;hasMagnetic=false;quality="medium";
        statusDetails="";status="waiting";
        if(magneticField==null && rotationVector==null && geomagneticRotation==null){
            mode=MODE_NONE;report("missing","الهاتف لا يملك حساس الشمال المغناطيسي");
            quality("unavailable");return;
        }
        if(rotationVector!=null && sensorManager.registerListener(this,rotationVector,SensorManager.SENSOR_DELAY_GAME)){
            mode=MODE_ROTATION;report("waiting","دمج مستشعرات الدوران");scheduleWatchdog();
        }else if(!tryGeomagnetic()) {
            tryFallback();
        }
    }
    private boolean tryGeomagnetic(){
        if(geomagneticRotation==null)return false;
        if(!sensorManager.registerListener(this,geomagneticRotation,SensorManager.SENSOR_DELAY_GAME))return false;
        mode=MODE_GEOMAGNETIC;report("fallback","وضع الاتجاه المغناطيسي");scheduleWatchdog();return true;
    }
    private void tryFallback(){
        if(magneticField==null || acceleration==null){
            mode=MODE_NONE;report("missing","مستشعر المغناطيسية أو التسارع غير موجود");
            quality("unavailable");return;
        }
        boolean a=sensorManager.registerListener(this,acceleration,SensorManager.SENSOR_DELAY_GAME);
        boolean m=sensorManager.registerListener(this,magneticField,SensorManager.SENSOR_DELAY_GAME);
        if(!a||!m){
            mode=MODE_NONE;report("blocked","تعذر تشغيل مستشعرات التسارع والمغناطيسية");
            return;
        }
        if(gyro!=null)sensorManager.registerListener(this,gyro,SensorManager.SENSOR_DELAY_GAME);
        mode=MODE_FALLBACK;report("fallback","مغناطيسية وتسارع"+(gyro!=null?" مع جيروسكوب":""));
        scheduleWatchdog();
    }

    private void scheduleWatchdog(){
        final int thisCycle=cycle;
        handler.postDelayed(()->{
            if(!running||cycle!=thisCycle)return;
            if(lastMeasurement>0 && SystemClock.elapsedRealtime()-lastMeasurement<4000)return;
            sensorManager.unregisterListener(this);
            if(mode==MODE_ROTATION && tryGeomagnetic())return;
            if(mode==MODE_ROTATION||mode==MODE_GEOMAGNETIC){tryFallback();return;}
            if(mode==MODE_FALLBACK)report("timeout","الحساسات لم ترسل قراءة صالحة، افحص الطاقة ومعايرة الجهاز");
        },4300);
    }

    public void stop(){
        if(!running)return;
        running=false;cycle++;mode=MODE_NONE;
        sensorManager.unregisterListener(this);
        lastCallback=0;
    }
    public void restart(){stop();start();}

    @Override public void onAccuracyChanged(Sensor sensor,int level) {
        if(sensor.getType()==Sensor.TYPE_MAGNETIC_FIELD ||
           sensor.getType()==Sensor.TYPE_ROTATION_VECTOR ||
           sensor.getType()==Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR){
            accuracy=level;
            if(level==SensorManager.SENSOR_STATUS_UNRELIABLE)quality("low");
            else if(level==SensorManager.SENSOR_STATUS_ACCURACY_HIGH)quality("good");
            else quality("medium");
        }
    }
    @Override public void onSensorChanged(SensorEvent event){
        if(!running)return;
        final int type=event.sensor.getType();
        if(mode==MODE_ROTATION && type==Sensor.TYPE_ROTATION_VECTOR){
            float[] matrix=new float[9];
            SensorManager.getRotationMatrixFromVector(matrix,event.values);
            sendMatrix(matrix,event.timestamp,0.48);
        }else if(mode==MODE_GEOMAGNETIC && type==Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR){
            float[] matrix=new float[9];
            SensorManager.getRotationMatrixFromVector(matrix,event.values);
            sendMatrix(matrix,event.timestamp,0.35);
        }else if(mode==MODE_FALLBACK){
            if(type==Sensor.TYPE_ACCELEROMETER){
                for(int i=0;i<3;i++)gravity[i]=hasGravity?gravity[i]*.76f+event.values[i]*.24f:event.values[i];
                hasGravity=true;
            }else if(type==Sensor.TYPE_MAGNETIC_FIELD){
                for(int i=0;i<3;i++)magnet[i]=hasMagnetic?magnet[i]*.74f+event.values[i]*.26f:event.values[i];
                hasMagnetic=true;
                double strength=Math.sqrt(magnet[0]*magnet[0]+magnet[1]*magnet[1]+magnet[2]*magnet[2]);
                if(strength<23||strength>75)quality("low");
                else if(accuracy==SensorManager.SENSOR_STATUS_ACCURACY_HIGH)quality("good");
                else quality("medium");
            }else if(type==Sensor.TYPE_GYROSCOPE && Double.isFinite(heading) && hasGravity){
                if(previousGyroTime>0){
                    double seconds=(event.timestamp-previousGyroTime)*1e-9;
                    double g=Math.sqrt(gravity[0]*gravity[0]+gravity[1]*gravity[1]+gravity[2]*gravity[2]);
                    if(seconds>0&&seconds<.15&&g>3){
                        double vertical=(event.values[0]*gravity[0]+event.values[1]*gravity[1]+event.values[2]*gravity[2])/g;
                        heading=mod360(heading-Math.toDegrees(vertical*seconds));
                    }
                }
                previousGyroTime=event.timestamp;
            }
            if(hasGravity && hasMagnetic && (type==Sensor.TYPE_MAGNETIC_FIELD||type==Sensor.TYPE_ACCELEROMETER)){
                float[] matrix=new float[9];
                if(SensorManager.getRotationMatrix(matrix,null,gravity,magnet))
                    sendMatrix(matrix,event.timestamp,gyro!=null?0.21:0.38);
            }
        }
    }

    private void sendMatrix(float[] matrix,long timestamp,double correctionGain){
        float[] remapped=new float[9];
        int rotation=windowManager.getDefaultDisplay().getRotation();
        int x=SensorManager.AXIS_X,y=SensorManager.AXIS_Y;
        switch(rotation){
            case Surface.ROTATION_90: x=SensorManager.AXIS_Y;y=SensorManager.AXIS_MINUS_X;break;
            case Surface.ROTATION_180: x=SensorManager.AXIS_MINUS_X;y=SensorManager.AXIS_MINUS_Y;break;
            case Surface.ROTATION_270: x=SensorManager.AXIS_MINUS_Y;y=SensorManager.AXIS_X;break;
        }
        if(!SensorManager.remapCoordinateSystem(matrix,x,y,remapped))return;
        float[] orientation=new float[3];
        SensorManager.getOrientation(remapped,orientation);
        double target=mod360(Math.toDegrees(orientation[0])+declination);
        if(!Double.isFinite(target))return;
        heading=Double.isFinite(heading)?mod360(heading+correctionGain*shortDelta(target,heading)):target;
        lastMeasurement=SystemClock.elapsedRealtime();
        if(!"active".equals(status))report("active",mode==MODE_ROTATION?"مستشعر الدوران":"حساس الاتجاه");
        if(timestamp-lastCallback>35000000L){
            lastCallback=timestamp;
            listener.onHeading(heading);
        }
    }
}

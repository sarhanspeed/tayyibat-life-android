package com.zizo.muslim;

import android.content.Context;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Surface;
import android.view.WindowManager;

public final class QiblaSensorEngine implements SensorEventListener {
    public interface Listener {
        void onHeading(double degrees);
        void onCalibration(String quality);
    }
    private final SensorManager manager;
    private final WindowManager windows;
    private final Listener callback;
    private final Sensor fused,accelerometer,magnetometer,gyroscope;
    private final float[] gravity=new float[3],mag=new float[3];
    private boolean haveGravity=false,haveMag=false,started=false;
    private long lastGyroTimestamp=0;
    private double lat=31.0409,lon=31.3785,declination=0;
    private double heading=Double.NaN;
    private int magAccuracy=SensorManager.SENSOR_STATUS_UNRELIABLE;
    private long lastEmit=0;
    private String lastAccuracy="";
    private static double norm(double a){return (a%360+360)%360;}
    private static double delta(double a,double b){return ((a-b+540)%360)-180;}

    public QiblaSensorEngine(Context context,Listener callback) {
        manager=(SensorManager)context.getSystemService(Context.SENSOR_SERVICE);
        windows=(WindowManager)context.getSystemService(Context.WINDOW_SERVICE);
        this.callback=callback;
        fused=manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        accelerometer=manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        magnetometer=manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        gyroscope=manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        setLocation(lat,lon);
    }
    public void setLocation(double latitude,double longitude) {
        if(!Double.isFinite(latitude)||!Double.isFinite(longitude)||Math.abs(latitude)>90||Math.abs(longitude)>180)return;
        lat=latitude;lon=longitude;
        declination=new GeomagneticField((float)latitude,(float)longitude,0,System.currentTimeMillis()).getDeclination();
    }
    public void start(){
        if(started)return;
        started=true;heading=Double.NaN;lastGyroTimestamp=0;
        if(fused!=null){
            manager.registerListener(this,fused,SensorManager.SENSOR_DELAY_GAME);
            if(magnetometer!=null)manager.registerListener(this,magnetometer,SensorManager.SENSOR_DELAY_NORMAL);
        }else{
            if(accelerometer!=null)manager.registerListener(this,accelerometer,SensorManager.SENSOR_DELAY_GAME);
            if(magnetometer!=null)manager.registerListener(this,magnetometer,SensorManager.SENSOR_DELAY_GAME);
            if(gyroscope!=null)manager.registerListener(this,gyroscope,SensorManager.SENSOR_DELAY_GAME);
        }
        if(fused==null&&(magnetometer==null||accelerometer==null))callback.onCalibration("unavailable");
    }
    public void stop(){if(started){manager.unregisterListener(this);started=false;}}
    private void notifyQuality(float strength) {
        String quality=(fused==null&&magnetometer==null)?"unavailable":
          (strength>0&&(strength<24||strength>72))||magAccuracy==SensorManager.SENSOR_STATUS_UNRELIABLE?"low":
          magAccuracy==SensorManager.SENSOR_STATUS_ACCURACY_HIGH?"good":"medium";
        if(!quality.equals(lastAccuracy)){lastAccuracy=quality;callback.onCalibration(quality);}
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){
        if(sensor.getType()==Sensor.TYPE_MAGNETIC_FIELD||sensor.getType()==Sensor.TYPE_ROTATION_VECTOR){
            magAccuracy=accuracy;notifyQuality(0);
        }
    }
    @Override public void onSensorChanged(SensorEvent event) {
        if(!started)return;
        final int t=event.sensor.getType();
        if(t==Sensor.TYPE_ACCELEROMETER) {
            for(int i=0;i<3;i++)gravity[i]=gravity[i]*.78f+event.values[i]*.22f;
            haveGravity=true;
        }else if(t==Sensor.TYPE_MAGNETIC_FIELD) {
            for(int i=0;i<3;i++)mag[i]=mag[i]*.75f+event.values[i]*.25f;
            haveMag=true;
            final float strength=(float)Math.sqrt(mag[0]*mag[0]+mag[1]*mag[1]+mag[2]*mag[2]);
            notifyQuality(strength);
        }
        if(fused!=null) {
            if(t!=Sensor.TYPE_ROTATION_VECTOR)return;
            float[] matrix=new float[9];
            SensorManager.getRotationMatrixFromVector(matrix,event.values);
            emitHeading(matrix,event.timestamp,1.0);
            return;
        }
        if(t==Sensor.TYPE_GYROSCOPE && gyroscope!=null && haveGravity && Double.isFinite(heading)){
            if(lastGyroTimestamp!=0){
                double seconds=(event.timestamp-lastGyroTimestamp)/1e9;
                if(seconds>0&&seconds<.2){
                    // Projection of gyro angular velocity on gravity isolates yaw, even when tilted.
                    double len=Math.sqrt(gravity[0]*gravity[0]+gravity[1]*gravity[1]+gravity[2]*gravity[2]);
                    if(len>1) {
                        double verticalOmega=(event.values[0]*gravity[0]+event.values[1]*gravity[1]+event.values[2]*gravity[2])/len;
                        heading=norm(heading-Math.toDegrees(verticalOmega*seconds));
                    }
                }
            }
            lastGyroTimestamp=event.timestamp;
        }
        if(!haveGravity||!haveMag)return;
        float[] matrix=new float[9];
        if(!SensorManager.getRotationMatrix(matrix,null,gravity,mag))return;
        // Magnetometer gives the absolute heading; gyroscope smooths rapid turns.
        emitHeading(matrix,event.timestamp,gyroscope!=null?0.08:0.28);
    }
    private void emitHeading(float[] matrix,long stamp,double gain) {
        float[] remap=new float[9];
        int rotation=windows.getDefaultDisplay().getRotation();
        int x=SensorManager.AXIS_X,y=SensorManager.AXIS_Y;
        switch(rotation){
            case Surface.ROTATION_90: x=SensorManager.AXIS_Y;y=SensorManager.AXIS_MINUS_X;break;
            case Surface.ROTATION_180: x=SensorManager.AXIS_MINUS_X;y=SensorManager.AXIS_MINUS_Y;break;
            case Surface.ROTATION_270: x=SensorManager.AXIS_MINUS_Y;y=SensorManager.AXIS_X;break;
        }
        if(!SensorManager.remapCoordinateSystem(matrix,x,y,remap))return;
        float[] orient=new float[3];
        SensorManager.getOrientation(remap,orient);
        double magnetic=norm(Math.toDegrees(orient[0])+declination);
        if(!Double.isFinite(heading))heading=magnetic;
        else heading=norm(heading+gain*delta(magnetic,heading));
        if(stamp-lastEmit>35000000L){
            lastEmit=stamp;callback.onHeading(heading);
        }
    }
}
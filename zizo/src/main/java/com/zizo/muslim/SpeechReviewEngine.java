package com.zizo.muslim;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;

public final class SpeechReviewEngine implements RecognitionListener {
    public interface Callback {void onSpeech(String status,String transcript);}
    private final Context context;
    private final Callback callback;
    private SpeechRecognizer recognizer;
    private boolean isRunning=false;
    private boolean allowServiceRecognition=false;
    public SpeechReviewEngine(Context context,Callback callback){this.context=context;this.callback=callback;}
    public boolean isRunning(){return isRunning;}
    public void start(boolean allowNetworkRecognition){
        cancel();
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            callback.onSpeech("error","لم يتم منح إذن الميكروفون");return;
        }
        try {
            boolean localAvailable=Build.VERSION.SDK_INT>=31&&SpeechRecognizer.isOnDeviceRecognitionAvailable(context);
            if(localAvailable)recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(context);
            else if(allowNetworkRecognition&&SpeechRecognizer.isRecognitionAvailable(context)) {
                recognizer=SpeechRecognizer.createSpeechRecognizer(context);
                allowServiceRecognition=true;
            } else {
                callback.onSpeech("unsupported","خدمة تعرّف صوت عربي دون اتصال غير متاحة");return;
            }
            recognizer.setRecognitionListener(this);
            Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ar-EG");
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,"ar-EG");
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
            isRunning=true;
            callback.onSpeech("listening","");
            recognizer.startListening(intent);
        }catch(Exception e){
            isRunning=false;callback.onSpeech("error","فشل بدء خدمة التعرف على الصوت");
            cancel();
        }
    }
    public void cancel(){
        isRunning=false;
        if(recognizer!=null){
            try{recognizer.cancel();recognizer.destroy();}catch(Exception ignored){}
            recognizer=null;
        }
    }
    private void finish(String status,String transcript) {
        isRunning=false;
        callback.onSpeech(status,transcript);
        if(recognizer!=null){try{recognizer.destroy();}catch(Exception ignored){}recognizer=null;}
    }
    @Override public void onReadyForSpeech(Bundle params){}
    @Override public void onBeginningOfSpeech(){}
    @Override public void onRmsChanged(float rmsdB){}
    @Override public void onBufferReceived(byte[] buffer){}
    @Override public void onEndOfSpeech(){}
    @Override public void onError(int error){
        String msg;
        switch(error){
            case SpeechRecognizer.ERROR_NO_MATCH:msg="لم يتعرف النظام على كلمات واضحة";break;
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:msg="لم يتم سماع أي كلام";break;
            case SpeechRecognizer.ERROR_NETWORK:msg="تعذر الاتصال بخدمة التعرف الصوتي";break;
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:msg="انتهت مهلة خدمة التعرف الصوتي";break;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:msg="إذن الميكروفون مرفوض";break;
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:msg="الميكروفون مشغول، حاول مرة أخرى";break;
            default:msg="تعذر التعرف على التلاوة ("+error+")";
        }
        finish("error",msg);
    }
    @Override public void onResults(Bundle results){
        ArrayList<String> candidates=results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        String transcript=(candidates==null||candidates.isEmpty())?"":candidates.get(0);
        finish(transcript.isEmpty()?"error":"done",transcript.isEmpty()?"لم يتم التقاط كلمات":transcript);
    }
    @Override public void onPartialResults(Bundle results){}
    @Override public void onEvent(int eventType,Bundle params){}
}
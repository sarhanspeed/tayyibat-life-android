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

/**
 * Android's SpeechRecognizer captures a spoken verse and produces final Arabic
 * transcription after speech ends. Text matching is performed locally by
 * tasmi-score.js; this is NOT phoneme-level tajweed/mahraj verification.
 *
 * On-device recognizer is preferred. The system recognizer may connect to a
 * third-party service and is used only with explicit opt-in from the user.
 * The app never saves or uploads microphone recordings of its own accord.
 */
public final class SpeechReviewEngine implements RecognitionListener {
    public interface Callback {void onSpeech(String status,String transcript);}
    private final Context context;
    private final Callback callback;
    private SpeechRecognizer recognizer;
    private boolean active=false,stopping=false,localMode=false,allowOnline=false,triedFallback=false;

    public SpeechReviewEngine(Context context,Callback callback){
        this.context=context;this.callback=callback;
    }
    public void start(boolean onlinePermitted) {
        cancel();
        allowOnline=onlinePermitted;triedFallback=false;
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            callback.onSpeech("error","إذن الميكروفون غير مسموح");return;
        }
        boolean offline=Build.VERSION.SDK_INT>=31&&SpeechRecognizer.isOnDeviceRecognitionAvailable(context);
        if(!offline && !onlinePermitted){
            callback.onSpeech("unsupported","خدمة التعرف العربي دون إنترنت غير متوفرة على هذا الهاتف. يمكنك السماح بخدمة الجهاز الاختيارية.");return;
        }
        begin(offline);
    }
    private void begin(boolean offline){
        try {
            if(offline && Build.VERSION.SDK_INT>=31)
                recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(context);
            else if(allowOnline && SpeechRecognizer.isRecognitionAvailable(context))
                recognizer=SpeechRecognizer.createSpeechRecognizer(context);
            else {
                callback.onSpeech("unsupported","خدمة التعرف على الكلام العربي غير متوفرة");return;
            }
            localMode=offline;stopping=false;active=true;
            recognizer.setRecognitionListener(this);
            Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ar-EG");
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,"ar-EG");
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
            callback.onSpeech("listening","");
            recognizer.startListening(intent);
        }catch(Exception ex){finish("error","تعذر تشغيل خدمة التعرف على الكلام العربي");}
    }
    public void stopAndReview(){
        if(!active||recognizer==null)return;
        if(!stopping){
            stopping=true;
            callback.onSpeech("reviewing","");
            try{recognizer.stopListening();}
            catch(Exception ex){finish("error","فشل إنهاء جلسة التسميع");}
        }
    }
    public void cancel(){
        active=false;stopping=false;
        if(recognizer!=null){
            try{recognizer.cancel();recognizer.destroy();}catch(Exception ignored){}
            recognizer=null;
        }
    }
    private void finish(String status,String transcript){
        active=false;stopping=false;
        if(recognizer!=null){
            try{recognizer.destroy();}catch(Exception ignored){}
            recognizer=null;
        }
        callback.onSpeech(status,transcript);
    }
    @Override public void onReadyForSpeech(Bundle data){}
    @Override public void onBeginningOfSpeech(){}
    @Override public void onRmsChanged(float value){}
    @Override public void onBufferReceived(byte[] data){}
    @Override public void onEndOfSpeech(){
        if(active)callback.onSpeech("reviewing","");
    }
    @Override public void onError(int error){
        if(!active)return;
        // API language support is model-dependent, not guaranteed by isOnDeviceRecognitionAvailable.
        if(localMode && allowOnline && !triedFallback &&
            (error==SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
             error==SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
             error==SpeechRecognizer.ERROR_SERVER ||
             error==SpeechRecognizer.ERROR_CLIENT)){
            triedFallback=true;cancel();
            begin(false);
            return;
        }
        String message;
        switch(error){
            case SpeechRecognizer.ERROR_NO_MATCH: message="لم يتم التعرف على كلمات كافية. حاول ببطء وفي مكان هادئ.";break;
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: message="لم يُسمع كلام. ابدأ القراءة بعد ضغط تسجيل.";break;
            case SpeechRecognizer.ERROR_NETWORK: message="خطأ في اتصال خدمة التعرف الصوتي";break;
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: message="انتهت مهلة الخدمة الصوتية";break;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: message="تم رفض إذن الميكروفون";break;
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: message="خدمة الميكروفون مشغولة الآن";break;
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:message="اللغة العربية غير متاحة في خدمة التعرف على هذا الهاتف";break;
            default:message="تعذر الحصول على نتيجة التسميع (رمز "+error+")";
        }
        finish("error",message);
    }
    @Override public void onResults(Bundle results){
        if(!active)return;
        ArrayList<String> options=results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        String speech=options==null||options.isEmpty()?"":options.get(0);
        finish(speech.trim().isEmpty()?"error":"done",
            speech.trim().isEmpty()?"لم تتضح كلمات التسميع، حاول مرة أخرى":speech);
    }
    @Override public void onPartialResults(Bundle results){
        if(!active)return;
        ArrayList<String> list=results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if(list!=null&&!list.isEmpty()&&!list.get(0).isEmpty())callback.onSpeech("partial",list.get(0));
    }
    @Override public void onEvent(int eventType,Bundle data){}
}

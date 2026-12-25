package info.flyun.chatair.watch;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.*;
import android.speech.RecognizerIntent;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import static info.flyun.chatair.watch.WatchUi.*;

/** Only explicit "完成" uploads a clip, except when the 120 second limit is reached. */
final class VoiceInput {
    private static final int MIC=62,SYSTEM=63;
    private final MainActivity ui;
    private Runnable granted,refused;
    private View asking;
    boolean pending;
    int cursor;
    private Clip recording;
    private LinearLayout controls;
    private String deferred;
    VoiceInput(MainActivity ui){this.ui=ui;}
    boolean busy(){return recording!=null||pending;}
    void microphone(Runnable ok,Runnable denied){
        if(ui.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){
            ok.run();return;
        }
        granted=ok;refused=denied;asking=ui.root;
        ui.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
    }
    void permission(int request,int[] results){
        if(request!=MIC)return;
        Runnable task=results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED?granted:refused;
        granted=refused=null;
        if(asking==ui.root && task!=null)task.run();
        asking=null;
    }
    private void prepare(){
        cursor=Math.max(0,ui.room.editor.getSelectionStart());ui.hideKeyboard();
    }
    void system(){
        if(busy() || ui.room.editor==null)return;
        prepare();
        Intent speech=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PROMPT,"说出内容，修改后再发送")
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
        try{
            pending=true;ui.startActivityForResult(speech,SYSTEM);
        }catch(ActivityNotFoundException|SecurityException bad){
            pending=false;
            ui.notice("系统听写不可用，可在语音与生图中配置 DeepSeek");
            ui.keyboard(ui.room.editor);
        }
    }
    void result(int code,int result,Intent data){
        if(code!=SYSTEM||!pending)return;
        pending=false;
        ArrayList<String> words=result==Activity.RESULT_OK && data!=null?
                data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS):null;
        if(words!=null&&!words.isEmpty())insert(words.get(0));
        else ui.notice("已保留原文，可继续输入");
    }
    private void insert(String text){
        EditText editor=ui.room.editor;
        if(editor==null){deferred=text;return;}
        editor.setSelection(Math.min(cursor,editor.length()));
        ui.room.insert(text);
    }
    void ready(){
        if(deferred!=null){insert(deferred);deferred=null;}
    }
    void start(){
        if(busy()||ui.room.editor==null)return;
        if(!ui.db.hasKey("asr")){system();return;}
        prepare();
        microphone(this::record,()->ui.notice("未授权麦克风，可长按麦克风使用系统听写"));
    }
    void cancel(){
        if(recording==null)return;
        recording.job.cancel();recording=null;
        controls.setKeepScreenOn(false);
        ui.layout.removeView(controls);controls=null;
        ui.root.footer.setVisibility(View.VISIBLE);
    }
    private void record(){
        if(recording!=null||ui.room.editor==null)return;
        ui.root.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        controls=ui.row();controls.setKeepScreenOn(true);controls.setPadding(ui.px(16),ui.px(7),ui.px(16),ui.px(13));
        controls.addView(ui.iconButton("取消听写","cross",ROSE,PANEL,this::cancel),ui.box(62,62));
        TextView timer=ui.label("启动录音…",22,SOFT,true);timer.setGravity(Gravity.CENTER);
        controls.addView(timer,ui.weight(62));
        Clip clip=new Clip(timer);recording=clip;
        controls.addView(ui.button("完成","check",DARK,ACCENT,()->{
            clip.finish=true;timer.setText("识别中…");
        }),ui.box(115,62));
        ui.root.footer.setVisibility(View.GONE);ui.layout.addView(controls,ui.box(MATCH,82));
        ServicePages.NETWORK.execute(clip);
    }
    @SuppressLint("MissingPermission")
    static AudioRecord recorder(boolean call){
        return recorder(call,null);
    }
    @SuppressLint("MissingPermission")
    static AudioRecord recorder(boolean call,AudioDeviceInfo preferred){
        int channel=AudioFormat.CHANNEL_IN_MONO,fmt=AudioFormat.ENCODING_PCM_16BIT;
        int min=AudioRecord.getMinBufferSize(16000,channel,fmt);
        if(min<=0)throw new IllegalStateException();
        AudioRecord mic=new AudioRecord(call?MediaRecorder.AudioSource.VOICE_COMMUNICATION:
                MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,channel,fmt,Math.max(6400,min*2));
        if(mic.getState()!=AudioRecord.STATE_INITIALIZED){mic.release();throw new IllegalStateException();}
        if(preferred!=null && android.os.Build.VERSION.SDK_INT>=23){
            try{mic.setPreferredDevice(preferred);}catch(RuntimeException ignored){}
        }
        return mic;
    }
    private final class Clip implements Runnable{
        final ServiceApi job=new ServiceApi();
        final TextView label;
        volatile boolean finish;
        Clip(TextView label){this.label=label;}
        void update(String text){ui.main.post(()->{if(recording==this)label.setText(text);});}
        @Override public void run(){
            boolean sent=false;
            try{
                byte[] wav=new byte[44+32000*120];
                int size=44,last=-1;
                AudioRecord mic=recorder(false);
                try{
                    mic.startRecording();
                    if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException();
                    while(!finish && !job.cancelled() && size<wav.length){
                        int read=mic.read(wav,size,Math.min(1600,wav.length-size));
                        if(read<=0)throw new IllegalStateException();
                        size+=read;
                        int seconds=(size-44)/32000;
                        if(last!=seconds){last=seconds;update("录音 "+seconds+" 秒");}
                    }
                }finally{mic.release();}
                if(job.cancelled())return;
                if(size<44+3200)throw new ServiceApi.Failure("录音太短");
                sent=true;update("识别中…");
                String url=ui.db.base("asr");
                String text=job.transcribe(url,ui.db.readKey("asr",url),wav,size);
                ui.main.post(()->{if(recording==this){cancel();insert(text);}});
            }catch(Exception bad){
                String why=sent || bad instanceof ServiceApi.Failure?ServiceApi.error(bad):"无法录音，请检查麦克风";
                ui.main.post(()->{if(recording==this){cancel();ui.notice(why);}});
            }
        }
    }
}

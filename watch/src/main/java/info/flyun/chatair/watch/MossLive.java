package info.flyun.chatair.watch;

import android.media.*;
import android.media.audiofx.AcousticEchoCanceler;
import android.os.SystemClock;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.LinkedHashSet;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.*;
import okio.ByteString;
import static info.flyun.chatair.watch.ServiceApi.text;

/** One duplex call. WebSocket callbacks never wait for an audio device or for UI work. */
final class MossLive extends WebSocketListener {
    interface Listener {
        void state(String state,String caption);
        void caption(boolean assistant,String id,String text,boolean revision);
        void ended(String reason);
        void voiceChanged(String id,boolean accepted);
        /** Announces the stable caption key of the current input turn. */
        default void inputTurn(String key) {}
        default void routeChanged() {}
    }
    private static final OkHttpClient CLIENT=WatchApi.CLIENT.newBuilder().readTimeout(0,TimeUnit.SECONDS)
            .pingInterval(15,TimeUnit.SECONDS).build();
    // Calling this on the worker triggers class initialization (including the shared
    // HTTP client) without requesting audio, opening sockets or reading credentials.
    static void prepare(){}
    private final Listener listener;
    private final AtomicBoolean ended=new AtomicBoolean();
    private volatile WebSocket socket;
    private final LivePlayer player=new LivePlayer(this);
    private final String prompt,initialVoice;
    private volatile String pendingVoice="";
    private JsonObject context;
    private final MossInputTurns inputs=new MossInputTurns();
    private String outputTurn="";
    private volatile int phase;
    static final int LISTEN=0,USER=1,THINK=2,ANSWER=3,MUTED=4;
    private final LinkedHashSet<String> cancelled=new LinkedHashSet<>();
    private JsonObject active;
    private String currentRun="";
    private volatile int stage=LISTEN;
    private volatile boolean speaking;
    volatile boolean muted,ready,speaker;
    private volatile AudioDeviceInfo preferredOutput,preferredInput;
    private volatile int routeGeneration;
    private volatile boolean echoCancellationActive;
    final boolean media;
    volatile int gain=LiveGain.DEFAULT,otherGain=-1;
    int stream(){return media?AudioManager.STREAM_MUSIC:AudioManager.STREAM_VOICE_CALL;}
    boolean canBoost(){return speaker && player.speakerRoute() && echoCancellationActive;}
    boolean speakerControls(){return speaker && !player.externalRoute();}
    int outputGain(){
        return speakerControls() || otherGain<0?gain:otherGain;
    }
    int visual(){return muted && stage!=ANSWER?MUTED:stage;}
    private volatile long softenUntil;
    private volatile boolean backchannel;
    boolean ducking(){
        return !muted && speaking && !backchannel && (stage==USER ||
                (stage==THINK && softenUntil!=0 && System.nanoTime()-softenUntil<0));
    }
    // Capture and playback arrive on independent threads. A buffered speaker
    // write after an interruption must never look like a new microphone onset.
    volatile float level;
    private volatile float micLevel;
    private volatile long speakerAt,micAt;
    float visualLevel(int state,long now){
        if(state==ANSWER)return now-speakerAt<100?level:0;
        if(state==LISTEN || state==USER)return now-micAt<100?micLevel:0;
        return 0;
    }
    MossLive(Listener listener,String prompt,String voice){this(listener,prompt,voice,true);}
    MossLive(Listener listener,String prompt,String voice,boolean media){
        this.listener=listener;this.prompt=prompt;initialVoice=voice;
        this.media=media;speaker=media;
    }
    static Request request(String base,String key){
        HttpUrl url=ServiceApi.liveEndpoint(base,"realtime").newBuilder()
                .addQueryParameter("model","moss-live-1.1").build();
        return ServiceApi.auth(url,"live",key).build();
    }
    synchronized void start(String base,String key){
        if(!closed())socket=CLIENT.newWebSocket(request(base,key),this);
    }
    boolean closed(){return ended.get();}
    void audioRoute(AudioDeviceInfo output,AudioDeviceInfo input){
        AudioDeviceInfo oldOutput=preferredOutput,oldInput=preferredInput;
        boolean oldSpeaker=speaker;
        boolean changed=(oldOutput==null)!=(output==null)||(oldOutput!=null&&output!=null&&oldOutput.getId()!=output.getId())
                ||(oldInput==null)!=(input==null)||(oldInput!=null&&input!=null&&oldInput.getId()!=input.getId());
        preferredOutput=output;preferredInput=input;
        speaker=output!=null && output.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
        if(changed||oldSpeaker!=speaker){
            routeGeneration++;
            listener.routeChanged();
        }
    }
    AudioDeviceInfo preferredOutput(){return preferredOutput;}
    AudioDeviceInfo preferredInput(){return preferredInput;}
    int routeGeneration(){return routeGeneration;}
    void audioRouteSettled(){
        routeGeneration++;
        listener.routeChanged();
    }
    static JsonObject event(String action){
        JsonObject o=new JsonObject();o.addProperty("action",action);return o;
    }
    static JsonObject configure(){
        JsonObject o=event("media.configure");
        JsonObject output=new JsonObject();output.addProperty("format","pcm16");output.addProperty("sample_rate",16000);
        JsonObject input=new JsonObject();input.addProperty("format","pcm16");
        o.add("input_audio",input);o.add("output_audio",output);o.addProperty("playback","client");
        return o;
    }
    static JsonObject voiceEvent(String id){
        JsonObject message=event("change_voice");message.addProperty("voice_name",id);return message;
    }
    synchronized boolean changeVoice(String id){
        if(!ready || closed() || !pendingVoice.isEmpty() || id.isEmpty())return false;
        pendingVoice=id;send(voiceEvent(id));return true;
    }
    private void updateSession(){
        JsonObject update=event("session.update"),session=new JsonObject();
        session.addProperty("reply_language","zh");
        if(!prompt.isEmpty())session.addProperty("instructions",prompt);
        update.add("session",session);send(update);
    }
    private void confirmVoice(boolean accepted){
        String id=pendingVoice;
        if(id.isEmpty())return;
        pendingVoice="";
        listener.voiceChanged(id,accepted);
        if(phase==1)updateSession();
    }
    void send(JsonObject message){
        WebSocket ws=socket;
        if(ws!=null && !closed() && !ws.send(message.toString()))fail("连接已断开");
    }
    synchronized void toggle(){
        if(!ready||closed())return;
        muted=!muted;notifyAll();
        if(muted && stage==USER)stage=speaking?ANSWER:LISTEN;
        JsonObject message=event("mic_state");message.addProperty("enabled",!muted);send(message);
        publish();
    }
    private void publish(){
        switch(visual()){
            case USER:status("你在说话",null);break;
            case THINK:status("正在思考",null);break;
            case ANSWER:status("正在回答",null);break;
            case MUTED:status("已静音",null);break;
            default:status("正在聆听",null);
        }
    }
    private void started(JsonObject d){
        String run=text(d,"run_id");
        if(run.isEmpty()||cancelled.contains(run))return;
        currentRun=run;active=d;
        outputTurn=run+"/"+text(d,"turn_id");
        backchannel="backchannel".equals(text(d,"kind"));
        softenUntil=0;speaking=true;
        if(!backchannel){stage=ANSWER;publish();}
    }
    // A playback acknowledgement can arrive after the next speech turn began.
    // Only release the state actually owned by the acknowledged reply.
    synchronized void drained(String run){
        if(!run.equals(currentRun))return;
        speaking=false;active=null;currentRun="";
        if(stage==ANSWER){stage=LISTEN;publish();}
    }
    private void discard(JsonObject d,boolean receipt){
        String run=text(d,"run_id");
        if(run.isEmpty() || !cancelled.add(run))return;
        if(cancelled.size()>32)cancelled.remove(cancelled.iterator().next());
        if(receipt)player.interrupt(d);else player.reset(d);
        drained(run);
    }
    synchronized boolean interrupt(){
        if(!ready || !speaking || active==null)return false;
        JsonObject reply=active;
        JsonObject cancel=event("response.cancel");cancel.addProperty("run_id",currentRun);
        send(cancel);
        discard(reply,true);
        return true;
    }
    @Override public synchronized void onOpen(WebSocket ws,Response response){
        if(closed()){ws.cancel();return;}
        socket=ws;
        send(event("attach_session"));
    }
    void status(String state,String caption){if(!closed())listener.state(state,caption);}
    private void require(int expected,JsonObject d){
        if(phase!=expected || !text(d,"error").isEmpty())throw new IllegalStateException();
        phase++;
    }
    @Override public synchronized void onMessage(WebSocket ws,String json){
        if(json.length()>256*1024){fail("通话事件过大");return;}
        try{
            JsonObject msg=JsonParser.parseString(json).getAsJsonObject();
            String action=text(msg,"action");
            if("session.closed".equals(action)){
                finish("通话已结束",false);ws.close(1000,"bye");return;
            }
            if(closed())return;
            JsonObject d=msg.has("data") && msg.get("data").isJsonObject()?msg.getAsJsonObject("data"):new JsonObject();
            switch(action){
                case "session_attached":
                    require(0,d);
                    if(initialVoice.isEmpty())updateSession();
                    else {pendingVoice=initialVoice;send(voiceEvent(initialVoice));}
                    break;
                case "voice_changed":
                    confirmVoice(pendingVoice.equals(text(d,"name")) && text(d,"error").isEmpty());break;
                case "session.updated":
                    require(1,d);send(configure());break;
                case "media.configured":
                    require(2,d);
                    JsonObject out=d.getAsJsonObject("output_audio");
                    if(!"pcm16".equals(text(out,"format")) || !"1".equals(text(out,"channels"))
                            || !"16000".equals(text(out,"sample_rate")))throw new IllegalStateException();
                    player.start();break;
                case "input.speech.started":
                    if(!muted){
                        String key=inputs.start();
                        listener.inputTurn(key);
                        stage=USER;publish();
                    }break;
                case "input.speech.stopped":
                    if(!muted){
                        inputs.stopped();
                        // Don't let the last word jump to full volume while a stop
                        // crosses the network. A speech notification is not a stop.
                        softenUntil=speaking?System.nanoTime()+300_000_000L:0;
                        stage=THINK;publish();
                    }
                    break;
                case "input.transcript.updated":case "input.transcript.done":case "input.transcript.revised":
                    String turn=text(d,"turn");
                    if(turn.isEmpty())turn=text(d,"turn_id");
                    MossInputTurns.Update update=inputs.transcript(action,turn,text(d,"text"));
                    if(update!=null){
                        if(update.current)listener.inputTurn(update.key);
                        listener.caption(false,update.key,update.text,update.revision);
                    }
                    break;
                case "input.completed":
                    String completed=text(d,"turn");
                    if(completed.isEmpty())completed=text(d,"turn_id");
                    if(inputs.completed(completed) && stage==THINK &&
                            "no_response".equals(text(d,"outcome"))){
                        softenUntil=0;
                        stage=speaking && !backchannel?ANSWER:LISTEN;
                        publish();
                    }
                    break;
                case "output.transcript.updated":case "output.transcript.done":
                    String run=text(d,"run_id");
                    if(cancelled.contains(run))break;
                    if(!run.isEmpty())outputTurn=run+"/"+text(d,"turn_id");
                    listener.caption(true,outputTurn,text(d,"text"),false);break;
                case "response.audio.started":started(d);break;
                case "response.audio.context":
                    context=d;
                    if(!speaking)started(d);
                    break;
                case "response.audio.done":
                    if(!cancelled.contains(text(d,"run_id")))player.offer(d,null);
                    break;
                case "response.audio.stop":discard(d,true);break;
                case "response.interrupted":
                    discard(d,false);
                    String cut=text(d,"run_id"),turnId=text(d,"turn_id");
                    if(!cut.isEmpty()&&!turnId.isEmpty() && d.has("text"))
                        listener.caption(true,cut+"/"+turnId,text(d,"text"),true);
                    break;
                case "response.ended":
                    String endedRun=text(d,"run_id");
                    if(cancelled.contains(endedRun)||(!currentRun.isEmpty()&&!currentRun.equals(endedRun)))break;
                    outputTurn="";
                    if("aborted".equals(text(d,"status"))){
                        if(!speaking && stage==THINK){stage=LISTEN;publish();}
                    }else if("failed".equals(text(d,"status"))){
                        discard(d,false);
                        if(stage!=USER){stage=LISTEN;status("正在聆听","回答失败，请再说一次");}
                    }
                    break;
                case "error":
                    if(!pendingVoice.isEmpty())confirmVoice(false);
                    else fail("通话服务返回错误，请检查设置和额度");
                    break;
            }
        }catch(RuntimeException invalid){fail("音频协议或会话配置不兼容");}
    }
    @Override public synchronized void onMessage(WebSocket ws,ByteString bytes){
        if(closed())return;
        if(phase!=3 || context==null || bytes.size()>512000 || bytes.size()%2!=0){
            fail("收到异常音频");return;
        }
        if(!cancelled.contains(text(context,"run_id")))player.offer(context,bytes.toByteArray());
        context=null;
    }
    void meter(byte[] pcm,int offset,int size){
        updateMeter(pcm,offset,size,false,SystemClock.uptimeMillis());
    }
    void updateMeter(byte[] pcm,int offset,int size,boolean microphone,long now){
        long sum=0;int n=0;
        for(int i=offset;i+1<offset+size;i+=16){
            int sample=(pcm[i]&255)|(pcm[i+1]<<8);
            sum+=(long)sample*sample;n++;
        }
        float value=(float)Math.min(1,Math.sqrt(sum/(double)Math.max(1,n))/5200);
        if(microphone){micLevel=value;micAt=now;}
        else{level=value;speakerAt=now;}
    }
    // Audio events can precede speaker initialization. Always signal readiness to the UI.
    synchronized boolean markSpeakerReady(){
        if(closed() || ready)return false;
        ready=true;
        if(!speaking)status("正在聆听","可以说话了");
        else publish();
        return true;
    }
    void speakerReady(){
        if(!markSpeakerReady())return;
        new Thread(this::record,"WatchMic").start();
    }
    private void record(){
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
        byte[] block=new byte[640];
        int failures=0,stable=0;
        try{
            while(!closed()){
                synchronized(this){
                    while(muted && !closed())wait();
                    if(closed())return;
                }
                AudioRecord mic=null;
                AcousticEchoCanceler echo=null;
                boolean reopen=false;
                int openedForRoute=routeGeneration();
                try{
                    mic=VoiceInput.recorder(true,preferredInput());
                    boolean echoEnabled=false;
                    try{
                        if(AcousticEchoCanceler.isAvailable()){
                            echo=AcousticEchoCanceler.create(mic.getAudioSessionId());
                            if(echo!=null){echo.setEnabled(true);echoEnabled=echo.getEnabled();}
                        }
                    }catch(RuntimeException ignored){}
                    echoCancellationActive=echoEnabled;
                    mic.startRecording();
                    if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)
                        throw new IllegalStateException();
                    while(!closed()&&!muted){
                        if(openedForRoute!=routeGeneration()){reopen=true;break;}
                        int n=mic.read(block,0,block.length);
                        if(closed()||muted)break;
                        if(n<=0){reopen=true;break;}
                        if((n&1)!=0)n--;
                        if(n<=0)continue;
                        if(++stable>=10){failures=0;stable=0;}
                        // Keep sending 16 kHz silence during local playback for server turn timing.
                        boolean protectedFrame=player.echoGuard.protect(block,n,SystemClock.elapsedRealtime());
                        if(!protectedFrame && (!speaking || stage==USER))
                            updateMeter(block,0,n,true,SystemClock.uptimeMillis());
                        WebSocket ws=socket;
                        if(ws==null){fail("连接已断开");return;}
                        if(ws.queueSize()>64000 || !ws.send(ByteString.of(block,0,n))){
                            fail("网络拥堵，请重连");return;
                        }
                    }
                }catch(RuntimeException bad){
                    reopen=true;
                }finally{
                    echoCancellationActive=false;
                    if(echo!=null)try{echo.release();}catch(RuntimeException ignored){}
                    if(mic!=null)try{mic.release();}catch(RuntimeException ignored){}
                }
                if(closed())return;
                if(reopen && !muted){
                    stable=0;
                    failures++;
                    if(failures>3){fail("无法启动麦克风");return;}
                    // Setup can fail transiently while an audio route is changing.
                    // Retry on this worker, never on the WebSocket or UI thread.
                    SystemClock.sleep(50L*failures);
                }
            }
        }catch(InterruptedException stop){Thread.currentThread().interrupt();}
        catch(RuntimeException bad){fail("无法启动麦克风");}
    }
    @Override public void onFailure(WebSocket ws,Throwable t,Response response){
        finish(response==null?"网络中断，请重试":WatchApi.httpError(response.code()),false);
    }
    @Override public void onClosing(WebSocket ws,int code,String reason){
        ws.close(1000,"bye");finish("通话已结束",false);
    }
    void fail(String reason){finish(reason,true);}
    void close(){finish("",true);}
    private synchronized void finish(String reason,boolean request){
        if(!ended.compareAndSet(false,true))return;
        ready=false;notifyAll();player.close();
        WebSocket ws=socket;
        if(ws!=null && request){
            if(phase==0)ws.cancel();
            else{
                ws.send(event("session.close").toString());
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(ws::cancel,3500);
            }
        }
        if(!reason.isEmpty())listener.ended(reason);
    }
}

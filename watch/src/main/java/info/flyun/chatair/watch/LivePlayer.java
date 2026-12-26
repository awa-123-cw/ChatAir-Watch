package info.flyun.chatair.watch;

import android.media.*;
import android.os.SystemClock;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Semaphore;
import static info.flyun.chatair.watch.ServiceApi.text;

/** PCM is acknowledged at the AudioTrack playback head, never at network arrival. */
final class LivePlayer extends Thread {
    private static final class Part {
        final String run,turn,chunk;
        final byte[] pcm;
        final boolean stop,ack;
        int offset,prepared;
        long start=-1,end;
        Part(JsonObject data,byte[] pcm,boolean stop,boolean ack){
            run=text(data,"run_id");turn=text(data,"turn_id");chunk=text(data,"chunk_id");
            this.pcm=pcm;this.stop=stop;this.ack=ack;
        }
        JsonObject receipt(String kind){
            JsonObject message=MossLive.event("playback."+kind);
            message.addProperty("run_id",run);message.addProperty("turn_id",turn);
            if(kind.equals("chunk.completed"))message.addProperty("chunk_id",chunk);
            return message;
        }
    }
    private final MossLive call;
    private final LinkedBlockingDeque<Part> incoming=new LinkedBlockingDeque<>(600);
    private final ArrayDeque<Part> sent=new ArrayDeque<>();
    private final AtomicInteger queued=new AtomicInteger();
    private final Semaphore signal=new Semaphore(0);
    private final LiveGain gain=new LiveGain();
    private final LinkedHashSet<String> dropped=new LinkedHashSet<>();
    private float attenuation=1;
    private long boostedThrough;
    private final AudioTrack.OnRoutingChangedListener changes=device->{
        if(isAlive() && !isInterrupted())trackRoute(device);
    };
    private volatile LiveAudioPolicy.PlaybackRoute route=LiveAudioPolicy.PlaybackRoute.UNKNOWN;
    boolean speakerRoute(){return route==LiveAudioPolicy.PlaybackRoute.SPEAKER;}
    boolean externalRoute(){return route==LiveAudioPolicy.PlaybackRoute.EXTERNAL;}
    final LiveAudioPolicy.EchoGuard echoGuard=new LiveAudioPolicy.EchoGuard();
    private long written,nextMeterFrame;
    private AudioTrack track;
    LivePlayer(MossLive call){super("WatchSpeaker");this.call=call;}
    void offer(JsonObject data,byte[] bytes){
        Part part=new Part(data,bytes,false,false);
        if(part.run.isEmpty()||part.turn.isEmpty()||bytes!=null && part.chunk.isEmpty()
                ||queued.addAndGet(bytes==null?0:bytes.length)>768000 ||!incoming.offerLast(part))
            call.fail("播放缓冲区异常");
        signal.release();
    }
    void interrupt(JsonObject data){
        if(!incoming.offerFirst(new Part(data,null,true,true)))call.fail("播放队列已满");
        signal.release();
    }
    void reset(JsonObject data){
        if(!incoming.offerFirst(new Part(data,null,true,false)))call.fail("播放队列已满");
        signal.release();
    }
    void close(){interrupt();}
    private void confirm(long head){
        while(!sent.isEmpty() && sent.peek().end<=head){
            Part p=sent.removeFirst();
            call.send(p.receipt(p.pcm==null?"completed":"chunk.completed"));
            if(p.pcm==null)call.drained(p.run);
        }
    }
    // A non-blocking write can be several syllables ahead of the playback head.
    // Read at most 20 ms of the already amplified, written PCM at the head.
    // The current part may still be in incoming after a partial write.
    private void meterPlayback(long head,Part writing){
        if(head<nextMeterFrame || head>=written)return;
        Part part=sent.isEmpty()?writing:sent.peek();
        if(part==null || part.pcm==null || part.start<0 || head<part.start)return;
        long frame=head-part.start;
        if(frame>=part.offset/2)return;
        int offset=(int)frame*2;
        int bytes=Math.min(640,part.offset-offset);
        call.meter(part.pcm,offset,bytes);
        nextMeterFrame=head+bytes/2;
    }
    private void stopRun(Part part){
        if(!dropped.add(part.run))return;
        if(dropped.size()>32)dropped.remove(dropped.iterator().next());
        long ms=0;
        // If the first write was partial it still lives at the head of incoming.
        Part current=sent.isEmpty()?incoming.peek():sent.peek();
        if(current!=null && part.run.equals(current.run) && current.start>=0){
            track.pause();
            long head=track.getPlaybackHeadPosition()&0xffffffffL;
            confirm(head);
            current=sent.isEmpty()?incoming.peek():sent.peek();
            if(current!=null && part.run.equals(current.run) && current.start>=0)
                ms=Math.max(0,Math.min(head,written)-current.start)/16;
            track.flush();sent.clear();written=0;boostedThrough=0;nextMeterFrame=0;
            echoGuard.playback(route,0,0,SystemClock.elapsedRealtime());
            if(!call.closed())track.play();
        }
        if(part.ack){
            JsonObject msg=part.receipt("stopped");msg.addProperty("played_audio_ms",ms);call.send(msg);
        }
    }
    private void trackRoute(AudioTrack device){
        try{
            if(android.os.Build.VERSION.SDK_INT>=36){
                java.util.List<AudioDeviceInfo> outputs=device.getRoutedDevices();
                java.util.ArrayList<LiveAudioPolicy.Type> types=new java.util.ArrayList<>();
                for(AudioDeviceInfo output:outputs)types.add(CallOutput.routeType(output));
                route=LiveAudioPolicy.playbackRoute(types);
            }else{
                AudioDeviceInfo active=device.getRoutedDevice();
                route=active==null?LiveAudioPolicy.PlaybackRoute.UNKNOWN
                        :LiveAudioPolicy.playbackRoute(CallOutput.routeType(active));
            }
        }catch(RuntimeException unavailable){route=LiveAudioPolicy.PlaybackRoute.UNKNOWN;}
    }
    // Audio policy can reject a new communication track while it is changing routes.
    // Only retry local setup, before recording or writing any PCM. Keep the call route.
    private void openSpeaker()throws InterruptedException{
        int channel=AudioFormat.CHANNEL_OUT_MONO,pcm=AudioFormat.ENCODING_PCM_16BIT;
        AudioAttributes voice=new AudioAttributes.Builder().setUsage(call.media?
                AudioAttributes.USAGE_MEDIA:AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        AudioFormat format=new AudioFormat.Builder().setSampleRate(16000).setChannelMask(channel).setEncoding(pcm).build();
        for(int attempt=0;!call.closed();attempt++){
            try{
                track=new AudioTrack.Builder().setAudioAttributes(voice).setAudioFormat(format)
                        .setBufferSizeInBytes(Math.max(4800,AudioTrack.getMinBufferSize(16000,channel,pcm))).build();
                AudioDeviceInfo preferred=call.preferredOutput();
                if(preferred!=null && android.os.Build.VERSION.SDK_INT>=23){
                    try{track.setPreferredDevice(preferred);}catch(RuntimeException ignored){}
                }
                track.play();
                trackRoute(track);
                track.addOnRoutingChangedListener(changes,new android.os.Handler(android.os.Looper.getMainLooper()));
                return;
            }catch(UnsupportedOperationException|IllegalStateException transientError){
                if(track!=null){track.release();track=null;}
                if(attempt>=3)throw transientError;
                Thread.sleep(100L<<attempt);
            }
        }
    }
    @Override public void run(){
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
        try{
            openSpeaker();
            if(call.closed())return;
            call.speakerReady();
            while(!call.closed()){
                AudioDeviceInfo preferred=call.preferredOutput();
                if(preferred!=null && android.os.Build.VERSION.SDK_INT>=23
                        && track.getPreferredDevice()!=preferred){
                    try{track.setPreferredDevice(preferred);}catch(RuntimeException ignored){}
                }
                long head=track.getPlaybackHeadPosition()&0xffffffffL;
                boolean duck=call.ducking();
                float scale=duck?.25f:1f;
                // A device change can reroute samples already buffered on the old
                // output. Protect this short tail until it has left the playback head.
                if(!call.canBoost() && head<boostedThrough)scale/=LiveGain.MAX/100f;
                if(scale!=attenuation){track.setVolume(scale);attenuation=scale;}
                echoGuard.playback(route,head,written,SystemClock.elapsedRealtime());
                confirm(head);
                Part p=incoming.peek();
                if(!duck)meterPlayback(head,p);
                if(p==null){
                    if(sent.isEmpty()){
                        // Wake up on the first packet after silence.
                        signal.drainPermits();
                        if(incoming.isEmpty())signal.acquire();
                    }else SystemClock.sleep(8);
                    continue;
                }
                if(p.stop){incoming.remove(p);stopRun(p);continue;}
                if(dropped.contains(p.run)){
                    incoming.remove(p);if(p.pcm!=null)queued.addAndGet(-p.pcm.length);continue;
                }
                // Do not mix two replies in a hardware buffer that may need flushing independently.
                if(!sent.isEmpty()&&!sent.peek().run.equals(p.run)){SystemClock.sleep(8);continue;}
                if(p.start<0)p.start=written;
                if(p.pcm!=null && p.offset<p.pcm.length){
                    // Transform at most 20ms ahead. A short write must not amplify the same samples twice.
                    if(p.prepared==p.offset){
                        int block=Math.min(640,p.pcm.length-p.offset);
                        // Check the track actually playing this block. A paired but inactive
                        // Bluetooth device must not disable amplification of the watch speaker.
                        trackRoute(track);
                        boolean speaker=call.canBoost();
                        int percent=call.outputGain();
                        // The write may be partial. Protect the whole prepared block
                        // as well as the 15 ms ramp it could leave in the next block.
                        if(speaker && percent>100)boostedThrough=written+block/2+240;
                        gain.apply(p.pcm,p.offset,block,percent,speaker);
                        p.prepared+=block;
                    }
                    LiveAudioPolicy.PlaybackRoute output=route;
                    long previous=echoGuard.beginWrite(output,SystemClock.elapsedRealtime());
                    int n=track.write(p.pcm,p.offset,p.prepared-p.offset,AudioTrack.WRITE_NON_BLOCKING);
                    if(n<=0)echoGuard.cancelWrite(previous);
                    if(n<0)throw new IllegalStateException();
                    if(n==0){SystemClock.sleep(6);continue;}
                    echoGuard.playback(output,head,written+n/2,SystemClock.elapsedRealtime());
                    written+=n/2;p.offset+=n;
                    if(p.offset<p.pcm.length)continue;
                }
                incoming.remove(p);
                if(p.pcm!=null)queued.addAndGet(-p.pcm.length);
                p.end=written;sent.addLast(p);
            }
        }catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
        catch(RuntimeException bad){call.fail("扬声器不可用");}
        finally{
            if(track!=null){try{track.removeOnRoutingChangedListener(changes);track.pause();track.flush();}catch(RuntimeException ignored){}track.release();}
            incoming.clear();sent.clear();
        }
    }
}

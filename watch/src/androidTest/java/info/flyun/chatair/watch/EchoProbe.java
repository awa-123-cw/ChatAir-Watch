package info.flyun.chatair.watch;

import android.app.Activity;
import android.media.*;
import android.os.SystemClock;
import java.util.Arrays;

/** Local opt-in probe. Only aggregate counts leave this method. */
final class EchoProbe {
    private static final int RATE=16000;
    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}

    static String run(Activity activity) {
        require(activity.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==0,"RECORD_AUDIO required");
        int in=AudioFormat.CHANNEL_IN_MONO,out=AudioFormat.CHANNEL_OUT_MONO,pcm=AudioFormat.ENCODING_PCM_16BIT;
        AudioRecord mic=new AudioRecord(MediaRecorder.AudioSource.MIC,RATE,in,pcm,
                Math.max(6400,AudioRecord.getMinBufferSize(RATE,in,pcm)));
        byte[] input=new byte[640];
        AudioTrack track=null;
        try {
            require(mic.getState()==AudioRecord.STATE_INITIALIZED,"mic initialization failed");
            short[] signal=new short[RATE/2];
            for(int i=0;i<signal.length;i++){
                double fade=Math.min(1,Math.min(i,signal.length-1-i)/320.0);
                signal[i]=(short)(3100*fade*Math.sin(2*Math.PI*700*i/RATE));
            }
            track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setChannelMask(out).setEncoding(pcm).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(signal.length*2).build();
            require(track.write(signal,0,signal.length)==signal.length,"incomplete local test tone");
            mic.startRecording();
            require(mic.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING,"mic unavailable");
            LiveAudioPolicy.EchoGuard guard=new LiveAudioPolicy.EchoGuard();
            long start=SystemClock.elapsedRealtime(),drain=-1;
            int played=0,blocked=0,tail=0,resumed=0,raw=0,leak=0;
            boolean started=false,speaker=false;
            while(SystemClock.elapsedRealtime()-start<3500 && resumed<10){
                int n=mic.read(input,0,input.length,AudioRecord.READ_NON_BLOCKING);
                require(n>=0,"microphone read failed");
                if(n==0){SystemClock.sleep(4);continue;}
                long now=SystemClock.elapsedRealtime();
                if(!started){
                    if(now-start<240)continue;
                    guard.beginWrite(LiveAudioPolicy.PlaybackRoute.UNKNOWN,now);
                    track.play();started=true;
                }
                long head=track.getPlaybackHeadPosition()&0xffffffffL;
                AudioDeviceInfo device=track.getRoutedDevice();
                LiveAudioPolicy.PlaybackRoute route=device==null?LiveAudioPolicy.PlaybackRoute.UNKNOWN:
                        LiveAudioPolicy.playbackRoute(CallOutput.routeType(device));
                require(route!=LiveAudioPolicy.PlaybackRoute.EXTERNAL,"disconnect headset for speaker probe");
                if(head>0 && head<signal.length && route==LiveAudioPolicy.PlaybackRoute.SPEAKER)speaker=true;
                guard.playback(route,head,signal.length,now);
                if(head>=signal.length && drain<0)drain=now;
                boolean nonzero=nonzero(input,n);
                boolean gated=guard.protect(input,n,now);
                if(drain<0){
                    if(head>0){played++;if(nonzero)raw++;if(gated)blocked++;}
                }else if(now-drain<LiveAudioPolicy.EchoGuard.TAIL_MS){
                    require(gated,"tail unprotected");tail++;
                }else{
                    require(!gated,"microphone stayed gated");
                    if(nonzero && nonzero(input,n))resumed++;
                }
                if(gated && nonzero(input,n))leak++;
            }
            String counts=" speaker="+speaker+" played="+played+" rawNonzero="+raw+" gated="+blocked+
                    " leaked="+leak+" tail="+tail+" resumed="+resumed;
            require(speaker && played>=8 && raw>0 && blocked==played && tail>0 && leak==0 && resumed>=3,counts);
            return "\nPASS echoProbe"+counts;
        } finally {
            Arrays.fill(input,(byte)0);
            mic.release();
            if(track!=null)track.release();
        }
    }
    private static boolean nonzero(byte[] bytes,int n){
        for(int i=0;i<n;i++)if(bytes[i]!=0)return true;
        return false;
    }
}

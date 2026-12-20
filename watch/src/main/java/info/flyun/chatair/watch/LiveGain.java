package info.flyun.chatair.watch;

/** PCM16 mono at 16 kHz. Gain is independent of the Android stream volume. */
final class LiveGain {
    // Keep mute, attenuation and unity unchanged. The upper four steps have more
    // headroom for quiet speech, subject to the envelope and soft limiter below.
    private static final int[] LEVELS={0,10,16,26,41,64,100,200,400,700,1200};
    static final int MAX=1200, DEFAULT=400;
    private static final int RAMP=240;
    private static final float MAX_DRIVE=MAX/100f;
    private float current=-1,target,ceiling=MAX_DRIVE;
    private int remaining;
    static int upgraded(int legacy){
        switch(legacy){
            case 150:return LEVELS[7];
            case 225:return LEVELS[8];
            case 335:return LEVELS[9];
            case 500:return LEVELS[10];
            default:return limit(legacy,true);
        }
    }
    static int limit(int percent,boolean speaker){
        return Math.max(0,Math.min(speaker?MAX:100,percent));
    }
    static int steps(boolean speaker){return speaker?LEVELS.length-1:6;}
    static int percent(int step,boolean speaker){return LEVELS[Math.max(0,Math.min(step,steps(speaker)))];}
    static int nearest(int percent,boolean speaker){
        int v=limit(percent,speaker);
        if(v==0)return 0;
        int n=1;
        while(n<steps(speaker) && v*2>LEVELS[n]+LEVELS[n+1])n++;
        return n;
    }
    void apply(byte[] b,int pos,int length,int percent,boolean speaker){
        float next=limit(percent,speaker)/100f;
        if(current<0)current=target=next;
        if(!speaker){current=Math.min(current,1);ceiling=MAX_DRIVE;}
        if(next!=target){target=next;remaining=RAMP;}
        if(current==1 && target==1)return;
        int end=pos+length;
        // At the highest settings allow brief consonant peaks to enter the soft
        // knee while keeping sustained vowels below a separate RMS ceiling.
        float cap=ceiling;
        int samples=Math.max(1,length/2);
        float strength=Math.max(0,(next-5)/(MAX_DRIVE-5));
        if(speaker && (current>1 || next>1)){
            int peak=1;
            long sum=0;
            for(int i=pos;i<end;i+=2){
                int sample=(b[i]&255)|(b[i+1]<<8);
                peak=Math.max(peak,Math.abs(sample));sum+=(long)sample*sample;
            }
            float rms=(float)Math.sqrt(sum/(double)samples);
            float peakLimit=(27000+20000*strength)/peak;
            float averageLimit=(23500+2000*strength)/Math.max(1,rms);
            cap=Math.max(1,Math.min(MAX_DRIVE,Math.min(peakLimit,averageLimit)));
        }
        // 3 ms attack. Release over 110-240 ms to avoid boosting between syllables.
        float releaseSamples=3840-2080*strength;
        float change=cap<ceiling?(cap-ceiling)/48
                :(cap-ceiling)*(1-(float)Math.exp(-samples/releaseSamples))/samples;
        for(int i=pos;i<end;i+=2){
            if(remaining>0){current+=(target-current)/remaining;remaining--;}
            ceiling=change<0?Math.max(cap,ceiling+change):Math.min(cap,ceiling+change);
            float drive=Math.min(current,ceiling);
            int v=(b[i]&255)|(b[i+1]<<8);
            float value=v*drive;
            if(drive>1){
                float excess=Math.abs(value)-24576;
                if(excess>0){
                    float limited=24576+excess*8190/(8190+excess);
                    float mix=Math.min(1,(drive-1)*8);
                    value=Math.copySign(limited*mix+Math.min(32766,Math.abs(value))*(1-mix),value);
                }
            }
            v=value<0?-Math.round(-value):Math.round(value);b[i]=(byte)v;b[i+1]=(byte)(v>>8);
        }
    }
}

package info.flyun.chatair.watch;

import static info.flyun.chatair.watch.Orbit.*;

/** Continuous call animation. Sound bends the inner currents more quickly than the shell. */
final class OrbFlow {
    static float responseScale(float answer){return responseScale(answer,ThemePalette.active.answerSqueeze);}
    static float responseScale(float answer,float squeeze){
        return 1-.11f*squeeze*Math.max(0,Math.min(1,answer));
    }

    float phase=.37f, tide=.37f, energy, swell;

    float input,thinking,answer,quiet;

    // A syllable reaches the core before the slower outer mechanism catches up.
    // Derive the accent from that separation, so a held vowel won't keep firing.
    float onset(){return smooth(energy-swell,.025f,.31f);}

    void advance(float seconds,float progress,float level,int state){
        float dt=Math.min(.064f,Math.max(0,seconds));
        // The recorder delivers 20 ms blocks before the server confirms a turn.
        // Respond locally without changing capture gain, VAD, or the call state.
        boolean listening=state==MossLive.LISTEN, user=state==MossLive.USER;
        float voice=user?1:listening?smooth(level,.055f,.23f):0;
        float weight=1-(float)Math.exp(-dt*(voice>input?16:10));
        input+=(voice-input)*weight;
        thinking+=((state==MossLive.THINK?1:0)-thinking)*weight;
        answer+=((state==MossLive.ANSWER?1:0)-answer)*weight;
        quiet+=((state==MossLive.MUTED?1:0)-quiet)*weight;
        if(listening || user){
            // A soft knee makes quiet consonants legible without magnifying room noise.
            float floor=user?.008f:.028f;
            float x=Math.max(0,level-floor)/(1-floor);
            level=3.4f*x/(1+2.4f*x);
        }else if(state!=MossLive.ANSWER)level=0;
        advance(dt,progress,level);
    }
    void advance(float seconds,float progress,float level){
        // Keep voice attack distinct from decay. Exponential smoothing has the same
        // time constant at 30, 60 and 90 Hz, including after a missed display frame.
        float dt=Math.max(0,Math.min(.064f,seconds));
        float target=Math.max(0,Math.min(1,level));
        energy+=(target-energy)*(1-(float)Math.exp(-dt*(target>energy?23:8)));
        swell+=(energy-swell)*(1-(float)Math.exp(-dt*6.8));
        float running=dt*smooth(progress,.43f,1)*(1-.62f*quiet+.54f*thinking+.13f*answer);
        tide+=running*(.72f+.34f*swell);
        phase+=running*(.92f+.12f*sin(tide*1.42f)+1.36f*swell);
    }
    static final int PREVIEW_MS=4000;
    private static float phrase(float s){
        // Separate syllables and pauses make the direction of the response visible.
        return .72f*smooth(s,.18f,.26f)*(1-smooth(s,.30f,.57f))
                +.88f*smooth(s,.53f,.66f)*(1-smooth(s,.74f,1.01f))
                +.50f*smooth(s,.98f,1.07f)*(1-smooth(s,1.10f,1.32f))
                +.70f*smooth(s,2.02f,2.14f)*(1-smooth(s,2.21f,2.47f))
                +.92f*smooth(s,2.43f,2.55f)*(1-smooth(s,2.63f,2.90f))
                +.58f*smooth(s,2.87f,2.96f)*(1-smooth(s,3.06f,3.29f))
                +.76f*smooth(s,3.25f,3.38f)*(1-smooth(s,3.42f,3.72f));
    }
    void preview(float seconds){
        energy=phrase(seconds);
        swell=.58f*phrase(seconds-.08f)+.30f*phrase(seconds-.21f);
        float ponder=smooth(seconds,1.13f,1.42f),speak=smooth(seconds,1.91f,2.19f);
        input=smooth(seconds,.16f,.37f)*(1-ponder);
        thinking=ponder*(1-speak);
        answer=speak*(1-smooth(seconds,3.55f,3.96f));
        quiet=0;
        tide=.37f+seconds*.72f;
        phase=.37f+seconds*.92f+.12f*(cos(.37f*1.42f)-cos(tide*1.42f))/(.72f*1.42f);
    }
}

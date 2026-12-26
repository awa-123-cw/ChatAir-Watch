package info.flyun.chatair.watch;

import static info.flyun.chatair.watch.Orbit.*;

/** Continuous call animation. Sound bends the inner currents more quickly than the shell. */
final class OrbFlow {
    static float connectionScale(float progress){
        float p=Math.max(0,Math.min(1,progress));
        float remaining=1-p;
        return 1-.52f*remaining*remaining*remaining;
    }
    static float responseScale(float answer){return responseScale(answer,ThemePalette.active.answerSqueeze);}
    static float responseScale(float answer,float squeeze){
        return 1-.11f*squeeze*Math.max(0,Math.min(1,answer));
    }

    float phase=.37f, tide=.37f, energy, swell;

    float input,thinking,answer,quiet;
    void advance(float seconds,float progress,float level,int state){
        float weight=1-(float)Math.exp(-Math.min(.064f,Math.max(0,seconds))*8.4);
        input+=((state==MossLive.USER?1:0)-input)*weight;
        thinking+=((state==MossLive.THINK?1:0)-thinking)*weight;
        answer+=((state==MossLive.ANSWER?1:0)-answer)*weight;
        quiet+=((state==MossLive.MUTED?1:0)-quiet)*weight;
        advance(seconds,progress,state==MossLive.MUTED?0:level);
    }
    void advance(float seconds,float progress,float level){
        // Keep voice attack distinct from decay. Exponential smoothing has the same
        // time constant at 30, 60 and 90 Hz, including after a missed display frame.
        float dt=Math.max(0,Math.min(.064f,seconds));
        float target=Math.max(0,Math.min(1,level));
        energy+=(target-energy)*(1-(float)Math.exp(-dt*(target>energy?15:5.5)));
        swell+=(energy-swell)*(1-(float)Math.exp(-dt*6.8));
        float running=dt*smooth(progress,.43f,1)*(1-.62f*quiet+.54f*thinking+.13f*answer);
        tide+=running*(.72f+.34f*swell);
        phase+=running*(.92f+.12f*sin(tide*1.42f)+1.36f*swell);
    }
    void preview(float seconds){
        energy=.64f*smooth(seconds,.36f,.81f)*(1-smooth(seconds,1.0f,1.6f))
                +.83f*smooth(seconds,1.7f,1.96f)*(1-smooth(seconds,2.1f,2.9f));
        swell=.52f*smooth(seconds,.42f,.96f)*(1-smooth(seconds,1.1f,1.76f))
                +.65f*smooth(seconds,1.8f,2.18f)*(1-smooth(seconds,2.3f,3.15f));
        answer=smooth(seconds,1.53f,1.86f)*(1-smooth(seconds,2.7f,3.2f));
        input=smooth(seconds,.2f,.56f)*(1-smooth(seconds,.98f,1.55f));
        tide=.37f+seconds*.72f;
        phase=.37f+seconds*.92f+.12f*(cos(.37f*1.42f)-cos(tide*1.42f))/(.72f*1.42f);
    }
}

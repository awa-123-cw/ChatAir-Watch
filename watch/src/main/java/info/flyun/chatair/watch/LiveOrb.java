package info.flyun.chatair.watch;

import android.animation.*;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.LinearInterpolator;
import static info.flyun.chatair.watch.Orbit.*;

/** Hand off the home artwork to the active theme’s live voice mark. */
final class LiveOrb extends View {
    static final int FLOW=0, TIDE=1, STARS=2, HALO=3;
    static final String[] LOOKS={"流光","潮汐","星尘","光环"};
    static int look(int saved){return saved>=0 && saved<LOOKS.length?saved:FLOW;}
    private final MainActivity ui;
    private final AirArt art;
    private final RectF wave;
    private final VoiceEmblem emblem;
    private final boolean preview;
    private final OrbFlow flow=new OrbFlow();
    private final Runnable frame=()->{this.scheduled=false;invalidate();};
    private float progress;
    private float expansion,connectionScale=OrbFlow.connectionScale(0);
    private boolean connecting=true;
    private ValueAnimator connectionAnimator;
    private long prior,settledAt;
    private boolean ambient,scheduled;
    MossLive audio;
    private long pulseAt=-1000;
    void pulse(){pulseAt=SystemClock.uptimeMillis();invalidate();}
    void freezeExpansion(){
        ValueAnimator running=connectionAnimator;
        connectionAnimator=null;
        if(running!=null)running.cancel();
    }
    void connecting(boolean value){
        freezeExpansion();
        connecting=value;
        expand(value?0:1);
        invalidate();
    }
    private void expand(float p){
        expansion=p;
        connectionScale=OrbFlow.connectionScale(p);
    }
    void connected(){
        if(!connecting)return;
        connecting=false;
        if(!ui.waveEnabled){expand(1);invalidate();return;}
        connectionAnimator=ValueAnimator.ofFloat(0,1);
        connectionAnimator.setDuration(Math.round(820*ThemePalette.active.motionScale));
        connectionAnimator.setInterpolator(new LinearInterpolator());
        connectionAnimator.addUpdateListener(a->{
            expand((float)a.getAnimatedValue());
            invalidate();
        });
        connectionAnimator.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator animation){
                if(connectionAnimator==animation){connectionAnimator=null;expand(1);invalidate();}
            }
        });
        connectionAnimator.start();
    }

    LiveOrb(MainActivity ui,AirArt art,RectF wave){
        this(ui,art,wave,style(ui.db.prefs.getInt("orbit",DEFAULT)),false);
    }
    LiveOrb(MainActivity ui,AirArt art,RectF wave,int style,boolean preview){
        this(ui,art,wave,style,preview,look(ui.db.prefs.getInt("orbLook",FLOW)));
    }
    LiveOrb(MainActivity ui,AirArt art,RectF wave,int style,boolean preview,int look){
        super(ui);this.ui=ui;this.art=art;this.wave=wave;this.preview=preview;
        if(preview){connecting=false;expand(1);}else move(1);
        emblem=new VoiceEmblem(ThemePalette.active,look(look),style);
        setContentDescription("通话光球，轻触打断回答");
    }
    void move(float value){
        if(value==1 && progress!=1)settledAt=SystemClock.uptimeMillis();
        progress=value;invalidate();
    }
    void previewConnection(float ms){
        expand(Math.max(0,Math.min(1,ms/(820f*ThemePalette.active.motionScale))));
        sample(1,Math.max(0,ms)*.001f);
    }
    void sample(float value,float seconds){
        if(!preview)return;
        progress=value;
        if(!ui.waveEnabled)expand(1);
        flow.preview(seconds);
        invalidate();
    }
    void active(boolean value){
        if(ambient!=value)prior=0;
        ambient=value;
        if(!value){
            removeCallbacks(frame);scheduled=false;
            if(!ui.waveEnabled && connectionAnimator!=null)connectionAnimator.end();
        }
        invalidate();
    }
    @Override protected void onDetachedFromWindow(){
        freezeExpansion();
        removeCallbacks(frame);scheduled=false;prior=0;super.onDetachedFromWindow();
    }
    static float ease(float t,float a,float b){return smooth(t,a,b);}

    @Override protected void onDraw(Canvas c){
        long now=getDrawingTime();
        boolean animate=ambient && ui.waveEnabled && hasWindowFocus() && isShown();
        float dt=prior==0?0:Math.max(0,Math.min(.064f,(now-prior)*.001f));prior=now;
        if(animate){
            float target=audio!=null && SystemClock.uptimeMillis()-audio.meterTime<180?audio.level:0;
            flow.advance(dt,progress,target,audio!=null?audio.visual():MossLive.LISTEN);
            if(!preview && progress<.26f)ui.waveTime+=Math.round(1000*dt*(1-smooth(progress,.04f,.26f)));
        }
        boolean comic=emblem.theme==ThemePalette.ULTRAVIOLET;
        boolean brass=emblem.theme==ThemePalette.EMBER;
        boolean snow=emblem.theme==ThemePalette.PORCELAIN;
        float gather=ease(progress,0,comic?.40f:.50f);
        float center=ease(progress,.02f,comic?.67f:.89f);
        float reveal=ease(progress,.12f,comic?.38f:.51f);
        float arc=4*center*(1-center);
        float x=wave.centerX()+(getWidth()*.5f-wave.centerX())*center;
        float targetY=getHeight()*(preview?.5f:.522f);
        float y=wave.centerY()+(targetY-wave.centerY())*center;
        float rest=preview?Math.min(getHeight()*.39f,getWidth()*.32f):Math.min(ui.px(94),Math.min(getHeight()*.19f,getWidth()*.31f));
        x+=rest*arc*(snow?.22f:comic?-.27f:brass?.11f:0);
        float beat=animate?ease(SystemClock.uptimeMillis()-pulseAt,0,315):1;
        float ripple=sin(PI*beat)*(1-beat);
        float radius=rest*connectionScale*OrbFlow.responseScale(flow.answer,ThemePalette.active.answerSqueeze);
        radius*=1+(.018f*sin(flow.tide*1.93f)+flow.swell*(.022f+.04f*flow.answer)
                -.04f*flow.thinking-.046f*flow.quiet-.075f*ripple)*expansion;
        int outer=c.save();
        c.translate(x,y);
        if(gather<1){
            c.save();
            float twist=brass?85:snow?-44:comic?14:0;
            c.rotate(gather*twist);
            float scale=1-gather;
            c.scale(scale*(1+(comic?.6f:0)*arc),scale);
            c.translate(-wave.width()*.5f,-wave.height()*.5f);
            c.scale(wave.width()/Math.max(1,art.getWidth()),wave.height()/Math.max(1,art.getHeight()));
            art.drawWave(c,0);
            c.restore();
        }
        if(reveal>0){
            float size=radius*(.55f+.45f*reveal)/100;
            float stretch=arc*(comic?.20f:snow?.05f:brass?0:.14f);
            c.scale(size*(1-stretch),size*(1+stretch));
            emblem.draw(c,flow,reveal,expansion,ripple);
        }
        c.restoreToCount(outer);
        // In a call, silence changes the current's velocity, never its frame clock.
        // A preview, setup prompt or disconnected session does not own a permanent ticker.
        if(animate && progress==1 && !scheduled &&
                (audio!=null?!audio.closed():now-settledAt<3200)){
            scheduled=true;
            postOnAnimation(frame);
        }
    }
}

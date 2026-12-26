package info.flyun.chatair.watch;

import android.animation.*;
import android.graphics.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;
import static info.flyun.chatair.watch.Orbit.*;

/** Hand off the home artwork to the active theme’s live voice mark. */
final class LiveOrb extends View {
    static final int FLOW=0, TIDE=1, STARS=2, HALO=3;
    static int look(int saved){return CallDesign.active().look(saved);}
    static final int PREVIEW_WAIT=1040;
    private final MainActivity ui;
    private final AirArt art;
    private final RectF wave;
    private final VoiceEmblem emblem;
    private final boolean preview;
    private final CallDesign design;
    final int duration;
    private final OrbFlow flow=new OrbFlow();
    CallBackdrop backdrop;
    private final Runnable frame=()->{
        scheduled=false;
        if(backdrop!=null)backdrop.update(flow,SystemClock.uptimeMillis());
        invalidate();
    };
    private float progress;
    private float expansion;
    private boolean connecting=true;
    private ValueAnimator connectionAnimator;
    private long prior,settledAt;
    private boolean ambient,scheduled;
    MossLive audio;
    private long pulseAt=-1000;
    private float touchX,touchY;
    void pulse(){
        // A successful interrupt can also come from a keyboard or accessibility.
        if(SystemClock.uptimeMillis()-pulseAt>180)press(0,0);
    }
    private void press(float x,float y){
        touchX=x;touchY=y;
        pulseAt=SystemClock.uptimeMillis();invalidate();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN && !preview && ambient && ui.waveEnabled
                && progress==1 && getScaleX()>.7f && audio!=null && audio.ready && !audio.closed()){
            float dx=event.getX()-getWidth()*.5f,dy=event.getY()-getHeight()*.522f;
            float reach=restRadius()*1.12f;
            if(reach>0 && dx*dx+dy*dy<=reach*reach)press(dx/reach,dy/reach);
        }
        return super.dispatchTouchEvent(event);
    }
    private float restRadius(){
        return preview?Math.min(getHeight()*.414f,getWidth()*.32f)
                :Math.min(ui.px(94),Math.min(getHeight()*.19f,getWidth()*.31f));
    }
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
    }
    void connected(){
        if(!connecting)return;
        connecting=false;
        if(!ui.waveEnabled){expand(1);invalidate();return;}
        connectionAnimator=ValueAnimator.ofFloat(0,1);
        connectionAnimator.setDuration(duration);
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
        this(ui,art,wave,CallDesign.active().entry(ui.db.prefs),false);
    }
    LiveOrb(MainActivity ui,AirArt art,RectF wave,int style,boolean preview){
        this(ui,art,wave,style,preview,CallDesign.active().look(ui.db.prefs));
    }
    LiveOrb(MainActivity ui,AirArt art,RectF wave,int style,boolean preview,int look){
        super(ui);this.ui=ui;this.art=art;this.wave=wave;this.preview=preview;
        if(preview){connecting=false;expand(1);}
        move(1);
        design=CallDesign.active();
        duration=design.duration(style);
        emblem=new VoiceEmblem(ui,design.look(look),design.entry(style));
        setContentDescription("通话光球，轻触打断回答");
    }
    void move(float value){
        if(value==1 && progress!=1)settledAt=SystemClock.uptimeMillis();
        progress=value;invalidate();
    }
    void previewConnection(float ms){
        if(!preview)return;
        // Time zero is the connection acknowledgement. The home handoff and
        // the waiting pose both precede it, as in CallPage.
        progress=Math.max(0,Math.min(1,1+(ms+PREVIEW_WAIT)/VoiceEmblem.entryMillis()));
        expand(ui.waveEnabled?Math.max(0,Math.min(1,ms/duration)):1);
        flow.preview(Math.max(0,ms-duration)*.001f);
        float elapsed=(Math.max(-PREVIEW_WAIT,Math.min(ms,duration))+PREVIEW_WAIT)*.001f;
        flow.phase+=elapsed*.92f;
        flow.tide+=elapsed*.72f;
        if(backdrop!=null)backdrop.update(flow,SystemClock.uptimeMillis());
        invalidate();
    }
    void sample(float value,float seconds){
        if(!preview)return;
        progress=value;
        if(!ui.waveEnabled)expand(1);
        flow.preview(seconds);
        if(backdrop!=null)backdrop.update(flow,SystemClock.uptimeMillis());
        invalidate();
    }
    String previewStatus(){
        if(flow.input>.45f)return "你在说话";
        if(flow.thinking>.45f)return "思考中";
        if(flow.answer>.45f)return "回答中";
        return "聆听中";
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
            boolean live=audio!=null && audio.ready && !audio.closed();
            int state=live?audio.visual():MossLive.LISTEN;
            float target=live?audio.visualLevel(state,SystemClock.uptimeMillis()):0;
            flow.advance(dt,progress,target,state);
            if(!preview && progress<.26f)ui.waveTime+=Math.round(1000*dt*(1-smooth(progress,.04f,.26f)));
        }
        boolean comic=emblem.theme==ThemePalette.ULTRAVIOLET;
        boolean brass=emblem.theme==ThemePalette.EMBER;
        boolean snow=emblem.theme==ThemePalette.PORCELAIN;
        float gather=ease(progress,.08f,comic?.47f:.58f);
        float center=ease(progress,.02f,comic?.67f:.89f);
        float reveal=ease(progress,.04f,comic?.40f:.49f);
        float arc=4*center*(1-center);
        float x=wave.centerX()+(getWidth()*.5f-wave.centerX())*center;
        float targetY=getHeight()*(preview?.5f:.522f);
        float y=wave.centerY()+(targetY-wave.centerY())*center;
        float rest=restRadius();
        x+=rest*arc*(snow?.22f:comic?-.27f:brass?.11f:0);
        float age=animate?SystemClock.uptimeMillis()-pulseAt:400;
        float press=ease(age,0,68)*(1-ease(age,68,205));
        float rebound=ease(age,94,210)*(1-ease(age,210,385));
        float lean=rest*(.069f*press-.022f*rebound);
        x+=touchX*lean;y+=touchY*lean;
        float radius=rest*design.scale(expansion)*OrbFlow.responseScale(flow.answer*expansion,ThemePalette.get(emblem.theme).answerSqueeze);
        radius*=1+(.015f*sin(flow.tide*1.93f)+flow.swell*(.022f+.04f*flow.answer)
                -.04f*flow.thinking-.046f*flow.quiet-.072f*press+.022f*rebound)*expansion;
        int outer=c.save();
        c.translate(x,y);
        if(gather<1){
            c.save();
            float twist=brass?85:snow?-44:comic?14:0;
            c.rotate(gather*twist);
            float scale=1-.17f*gather;
            c.scale(scale*(1+(comic?.6f:0)*arc),scale);
            c.translate(-wave.width()*.5f,-wave.height()*.5f);
            c.scale(wave.width()/Math.max(1,art.getWidth()),wave.height()/Math.max(1,art.getHeight()));
            art.drawWave(c,gather);
            c.restore();
        }
        if(reveal>0){
            float mini=1-ease(getScaleX(),.39f,.71f);
            float size=(radius+(rest-radius)*mini)*(.73f+.27f*reveal)/100;
            float stretch=arc*(comic?.20f:snow?.05f:brass?0:.14f);
            c.scale(size*(1-stretch),size*(1+stretch));
            if(mini<1)emblem.draw(c,flow,reveal,expansion,press,1-mini);
            if(mini>0)emblem.badge(c,flow,reveal*mini);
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

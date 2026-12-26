package info.flyun.chatair.watch;

import android.animation.*;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.LinearInterpolator;
import static info.flyun.chatair.watch.Orbit.*;

/** Draw the same ribbon surface all the way into the sphere, in window coordinates. */
final class LiveOrb extends View {
    static final int FLOW=0, TIDE=1, STARS=2, HALO=3;
    static final String[] LOOKS={"流光","潮汐","星尘","光环"};
    static int look(int saved){return saved>=0 && saved<LOOKS.length?saved:FLOW;}
    private final int look;
    private final MainActivity ui;
    private final AirArt art;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final OrbMaterial material;
    private final RectF wave;
    private final Orbit point=new Orbit();
    private static final int THREADS=3;
    private final Path[] front={new Path(),new Path(),new Path(),new Path()};
    private final Path[] back={new Path(),new Path(),new Path(),new Path()};
    private static final int STEPS=64;
    private final float[] xs=new float[STEPS+1],ys=new float[STEPS+1],zs=new float[STEPS+1];
    private final float[] dx=new float[STEPS+1],dy=new float[STEPS+1];
    private final Shader threads,seed;
    private final int style;
    private final boolean preview;
    private final Shader glass,halo,caustic,edge,rim,focus;
    private final Matrix matrix=new Matrix();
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
        super(ui);this.ui=ui;this.art=art;this.wave=wave;this.style=style;this.preview=preview;
        if(preview){connecting=false;expand(1);}else move(1);
        this.look=look(look);
        ThemePalette theme=ThemePalette.active;
        threads=new LinearGradient(-92,-61,73,87,
                new int[]{theme.waveA,theme.waveLight,theme.accent,0xffffffff,theme.waveB},null,Shader.TileMode.CLAMP);
        seed=new RadialGradient(0,0,1,new int[]{theme.waveLight,0xf1000000|(theme.orbAccent&0x00ffffff),
                0xd5000000|(theme.waveA&0x00ffffff),0x90000000|(theme.waveDark&0x00ffffff),
                0x00000000|(theme.waveDark&0x00ffffff)},new float[]{0,.17f,.45f,.78f,1},Shader.TileMode.CLAMP);
        glass=new RadialGradient(-31,-49,153,new int[]{theme.orbLight,theme.orbAccent,theme.orbMid,
                theme.orbDark,theme.waveDark,theme.accent},new float[]{0,.25f,.46f,.75f,.90f,1},Shader.TileMode.CLAMP);
        halo=new RadialGradient(0,0,138,new int[]{0x00000000,0x46000000|(theme.orbAccent&0x00ffffff),
                0x00000000|(theme.orbAccent&0x00ffffff)},new float[]{.31f,.65f,1},Shader.TileMode.CLAMP);
        caustic=new RadialGradient(0,0,1,new int[]{0xe1ffffff,0xa8000000|(theme.orbAccent&0x00ffffff),
                0x48000000|(theme.waveA&0x00ffffff),0x00000000|(theme.accent&0x00ffffff)},
                new float[]{0,.21f,.56f,1},Shader.TileMode.CLAMP);
        edge=new RadialGradient(0,0,100,new int[]{0x00000000|(theme.orbDark&0x00ffffff),
                0x17000000|(theme.orbDark&0x00ffffff),0x58000000|(theme.orbDark&0x00ffffff),
                0x40000000|(theme.orbMid&0x00ffffff),0x96000000|(theme.orbAccent&0x00ffffff),
                0x00000000|(theme.accent&0x00ffffff)},new float[]{.48f,.73f,.886f,.94f,.978f,1},Shader.TileMode.CLAMP);
        rim=new SweepGradient(0,0,new int[]{0x00000000|(theme.accent&0x00ffffff),
                0xca000000|(theme.waveLight&0x00ffffff),0x09000000|(theme.waveA&0x00ffffff),
                0x00000000|(theme.waveB&0x00ffffff),0x00000000|(theme.accent&0x00ffffff),
                0xff000000|(theme.ink&0x00ffffff),0x80000000|(theme.waveA&0x00ffffff),
                0x00000000|(theme.accent&0x00ffffff)},new float[]{0,.175f,.34f,.48f,.54f,.667f,.76f,1});
        focus=new RadialGradient(0,0,24,0xeeffffff,0x00000000|(theme.accent&0x00ffffff),Shader.TileMode.CLAMP);
        material=new OrbMaterial(getResources(),this.look);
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
        float straighten=ease(progress,0,.26f);
        float center=ease(progress,.06f,.72f);
        float gather=ease(progress,0,.30f);
        float inflate=ease(progress,.49f,.95f);
        float seal=ease(progress,.165f,.56f);
        float x=wave.centerX()+(getWidth()*.5f-wave.centerX())*center;
        float targetY=getHeight()*(preview?.5f:.522f);
        float y=wave.centerY()+(targetY-wave.centerY())*center;
        // Narrow the wave by bending its individual strands. No picture of the wave is rotated.
        float rest=preview?Math.min(getHeight()*.39f,getWidth()*.32f):Math.min(ui.px(94),Math.min(getHeight()*.19f,getWidth()*.31f));
        // Only the home mark inherits the source width. The first spherical
        // frame is bounded by the waiting radius, regardless of hero layout.
        float radius=rest*(.74f+.26f*ease(progress,.1f,.90f));
        float breathe=flow.tide*1.93f;
        float beat=animate?ease(SystemClock.uptimeMillis()-pulseAt,0,315):1;
        float ripple=sin(PI*beat)*(1-beat);
        radius*=1+inflate*(.018f*ThemePalette.active.breathe*sin(breathe)+flow.swell*(.022f+.04f*flow.answer)
                -.04f*flow.thinking-.046f*flow.quiet-.075f*ripple);
        radius*=connectionScale*OrbFlow.responseScale(flow.answer,ThemePalette.active.answerSqueeze);
        int outer=c.save();
        c.translate(x,y);
        if(progress<.272f){
            c.save();
            float folded=Math.min(1,2*rest*connectionScale/Math.max(1,wave.width()));
            c.scale(1-(1-folded)*gather,1);
            c.translate(-wave.width()*.5f,-wave.height()*.5f);
            c.scale(wave.width()/Math.max(1,art.getWidth()),wave.height()/Math.max(1,art.getHeight()));
            art.drawWave(c,straighten);
            c.restore();
        }
        if(progress>.078f){
            c.scale(radius/100,radius/100);
            point.set(style,progress,flow.phase);
            float spread=ease(progress,.16f,.55f);
            float threadFade=ease(progress,.10f,.231f)*(1-ease(progress,.52f,.83f));
            if(threadFade>=.012f)traceThreads(spread);
            paintThreads(c,false,spread,(1-.87f*seal)*threadFade);
            float open=ease(progress,.219f,.66f);
            // The same cloud field is visible inside the horizontal wave, on the
            // leading edge of the turn and after the two ribbons sink into it.
            if(seal<1){
                float depth=ease(progress,.078f,.27f)*(1-seal*.82f);
                c.save();c.rotate(point.degrees());
                c.scale(1,.082f+.918f*open);
                brush.setStyle(Paint.Style.FILL);brush.setShader(seed);
                matrix.setScale(107+9*open,126);seed.setLocalMatrix(matrix);
                brush.setAlpha((int)(depth*243));c.drawOval(-116,-126,116,126,brush);
                light(c,0,0,109,38+27*open,0,.77f*depth);
                c.restore();
            }
            if(seal>0){
                c.save();
                if(open<1){
                    float tilt=point.degrees();
                    c.rotate(tilt);c.scale(1,.052f+.948f*open);
                    c.rotate(-tilt*ease(progress,.28f,.66f));
                }
                paintSphere(c,seal,open);
                c.restore();
            }
            paintThreads(c,true,spread,threadFade*(1-.23f*seal));
            if(expansion>0 && expansion<1 && progress==1){
                // The chosen entry orbits the shell without changing its silhouette.
                float opacity=sin(PI*expansion);
                point.set(style,.24f+.52f*expansion,flow.phase);
                traceThreads(1);
                paintThreads(c,true,1,opacity);
            }
            if(beat<1){
                brush.setShader(null);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(1.8f);
                brush.setColor(ThemePalette.active.waveLight);brush.setAlpha((int)(ripple*187));
                c.drawCircle(0,0,101+beat*38,brush);
            }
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
    // Project once for both passes. Split segments exactly at the sphere's equator
    // so they do not jump forward a whole segment at an occlusion boundary.
    private void traceThreads(float spread){
        for(int i=0;i<front.length;i++){front[i].rewind();back[i].rewind();}
        // A main strand and one batched path for its finer filaments, per hemisphere.
        int count=progress<.29f?1:THREADS;
        for(int line=0;line<count;line++){
            int group=line==0?0:1;
            Path near=front[group],far=back[group];
            float k=(line%2==0?-1:1)*((line+1)/2)*.67f;
            for(int s=0;s<2;s++){
                point.at(-1,s,k);
                float x=100*point.x,y=100*point.y,z=point.z;
                (z>=0?near:far).moveTo(x,y);
                if(line==0){xs[0]=x;ys[0]=y;zs[0]=z;}
                for(int i=1;i<=STEPS;i++){
                    point.at(i*(2f/STEPS)-1,s,k);
                    float nx=100*point.x,ny=100*point.y;
                    if(line==0){xs[i]=nx;ys[i]=ny;zs[i]=point.z;}
                    if((z>=0)!=(point.z>=0)){
                        float t=z/(z-point.z),mx=x+(nx-x)*t,my=y+(ny-y)*t;
                        (z>=0?near:far).lineTo(mx,my);
                        (z>=0?far:near).moveTo(mx,my);
                    }
                    (point.z>=0?near:far).lineTo(nx,ny);
                    x=nx;y=ny;z=point.z;
                }
                if(line==0)weave(spread);
            }
        }
    }
    // Offset along the local normal, so the silk tapers both at its tips and
    // where it turns edge-on. No stroke caps at the hemisphere boundaries.
    private void weave(float spread){
        int first=0;
        for(int i=0;i<=STEPS;i++){
            int l=Math.max(0,i-2),r=Math.min(STEPS,i+2);
            float x=xs[r]-xs[l],y=ys[r]-ys[l];
            float u=(2f/STEPS)*i-1;
            float width=(1-u*u)*(4.8f+spread*7.4f+Math.abs(zs[i])*10.4f);
            float scale=width/(float)Math.sqrt(x*x+y*y+.0001f);
            dx[i]=-y*scale;dy[i]=x*scale;
            if(i<STEPS && (zs[first]>=0)==(zs[i]>=0))continue;
            if(i<STEPS){dx[i]=0;dy[i]=0;}
            for(int j=first+1;j<i;j++){
                float taper=smooth(Math.min(j-first,i-j),0,6);
                dx[j]*=taper;dy[j]*=taper;
            }
            Path[] side=zs[first]>=0?front:back;
            for(int pass=0;pass<2;pass++){
                float w=pass==0?1:.42f;
                Path band=side[pass+2];
                band.moveTo(xs[first],ys[first]);
                for(int j=first+1;j<=i;j++)band.lineTo(xs[j]+dx[j]*w,ys[j]+dy[j]*w);
                for(int j=i-1;j>=first;j--)band.lineTo(xs[j]-dx[j]*w,ys[j]-dy[j]*w);
                band.close();
            }
            first=i;
        }
    }
    private void paintThreads(Canvas c,boolean facing,float spread,float opacity){
        if(opacity<.012f)return;
        Path[] side=facing?front:back;
        brush.setStyle(Paint.Style.FILL);brush.setShader(threads);
        brush.setAlpha(Math.round((facing?96:48)*opacity));c.drawPath(side[2],brush);
        brush.setAlpha(Math.round((facing?105:66)*opacity));c.drawPath(side[3],brush);
        brush.setStyle(Paint.Style.STROKE);brush.setStrokeCap(Paint.Cap.ROUND);
        for(int line=0;line<2;line++){
            Path stroke=side[line];
            if(line==0){
                brush.setStrokeWidth(4.6f);
                brush.setAlpha((int)((facing?58:27)*opacity));c.drawPath(stroke,brush);
            }
            brush.setStrokeWidth(line==0?1.28f+.67f*spread:.88f);
            brush.setAlpha((int)((line==0?235:148*spread)*(facing?1:.55f+.45f*(1-spread))*opacity));
            c.drawPath(stroke,brush);
        }
        if(style==SPIRAL && spread>0){
            // The two small travelling points of light follow the ribbons into the globe.
            for(int strand=0;strand<2;strand++){
                float t=smooth(progress,.29f,.87f);
                point.at((strand==0?1:-1)*(.93f-1.86f*t),strand,0);
                if((point.z>=0)!=facing)continue;
                float glow=opacity*sin(PI*t)*(.8f+.2f*point.z);
                c.save();c.translate(point.x*100,point.y*100);c.scale(.54f,.54f);
                brush.setStyle(Paint.Style.FILL);brush.setShader(focus);brush.setAlpha((int)(glow*156));
                c.drawCircle(0,0,24,brush);
                brush.setShader(null);brush.setColor(ThemePalette.active.waveLight);brush.setAlpha((int)(glow*254));
                c.drawCircle(0,0,4,brush);c.restore();
            }
        }
    }
    private void paintSphere(Canvas c,float seal,float open){
        float phase=flow.phase,tide=flow.tide;
        float voice=flow.energy*flow.answer;
        float glow=seal*(1-.78f*flow.quiet);
        brush.setStyle(Paint.Style.FILL);brush.setShader(halo);
        brush.setAlpha(Math.round((161+87*flow.swell)*glow));c.drawCircle(0,0,138,brush);
        material.draw(c,flow,open,seal);
        brush.setShader(null);brush.setStyle(Paint.Style.FILL);brush.setColor(ThemePalette.active.orbTint);
        brush.setAlpha(Math.round(seal*(18+15*flow.answer+10*flow.swell)));c.drawCircle(0,0,94,brush);
        float pull=flow.thinking+.58f*flow.input;
        float distance=59-37*pull+10*voice;
        float a=phase*.93f;
        float cx=distance*cos(a),cy=distance*sin(a);
        light(c,cx,cy,54,35,57*a,glow*(.23f+.36f*pull+.25f*voice));
        light(c,-cx,-cy,42,31,57*a,glow*(.18f+.34f*pull));
        if(look==STARS)stars(c,glow);
        if(look==HALO)rings(c,glow);
        if(flow.quiet>.005f){
            brush.setStyle(Paint.Style.FILL);brush.setShader(null);brush.setColor(ThemePalette.active.orbDark);
            brush.setAlpha(Math.round(seal*154*flow.quiet));c.drawCircle(0,0,99,brush);
        }
        // The reflection keeps its own horizon. It should never look painted onto
        // the cloud, even when the inner vortex reverses direction during speech.
        brush.setStyle(Paint.Style.FILL);brush.setShader(edge);
        brush.setAlpha(Math.round(225*seal));c.drawCircle(0,0,100,brush);
        brush.setStyle(Paint.Style.STROKE);brush.setShader(rim);
        matrix.setRotate(23*sin(tide*.78f)-11);rim.setLocalMatrix(matrix);
        brush.setAlpha(Math.round(glow*230));brush.setStrokeWidth(1.55f);c.drawCircle(0,0,98.1f,brush);
        c.save();c.rotate(-19+12*sin(tide*.86f));
        light(c,-10,-89,37,7,0,glow*.59f);
        light(c,20,86,32,7,-12,glow*.44f);
        c.restore();
        if(flow.answer+flow.input>.015f){
            float echo=flow.energy*(flow.answer+flow.input);
            brush.setShader(rim);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(1.3f);
            brush.setAlpha(Math.round(122*echo*glow));c.drawCircle(0,0,101+6*flow.swell,brush);
        }
    }
    private void light(Canvas c,float x,float y,float w,float h,float degrees,float strength){
        brush.setStyle(Paint.Style.FILL);brush.setShader(caustic);brush.setAlpha(Math.round(255*strength));
        c.save();c.translate(x,y);c.rotate(degrees);
        // The shader is in the current canvas's coordinate system.
        matrix.setScale(w,h);caustic.setLocalMatrix(matrix);
        c.drawOval(-w,-h,w,h,brush);c.restore();
    }
    private void stars(Canvas c,float seal){
        float time=flow.phase,slow=flow.tide;
        c.save();c.rotate(-28+15*sin(slow*.8f));
        light(c,0,0,104,32+flow.swell*22,0,seal*.5f);
        // A tilted three-arm spiral. Differential angular velocity makes the
        // centre lead the outer dust, with perspective on the nearer half.
        for(int i=0;i<186;i++){
            float u=(i%62+1)/62f;
            float angle=time*(.57f+.66f*(1-u))+i/62*2.094395f+u*5.65f+.18f*sin(i*31.7f);
            float r=(9+u*88)*(1+.04f*sin(slow+4*u)+flow.swell*.055f);
            float z=sin(angle),depth=1+z*u*.16f;
            float x=r*cos(angle)*depth,y=r*z*(.46f+.13f*sin(slow*.87f))+sin(i*7.32f+slow)*(2+u*7);
            float brightness=.66f+.34f*cos(i*3.173f+time*1.52f);
            float size=(i%8==0?2.18f:1.17f)*depth*(brightness*.65f+.4f+flow.energy*.34f);
            if(i%13==0)light(c,x,y,9,9,0,seal*.52f*brightness);
            brush.setShader(null);brush.setColor(i%3==0?ThemePalette.active.accent:ThemePalette.active.ink);
            brush.setAlpha(Math.round(seal*brightness*(200+53*z)));c.drawCircle(x,y,size,brush);
        }
        light(c,0,0,39+14*flow.energy,31+flow.swell*9,0,seal);
        light(c,0,0,33,5,0,seal);light(c,0,0,5,24,0,seal*.8f);
        c.restore();
    }

    private void rings(Canvas c,float seal){
        float time=flow.phase,slow=flow.tide;
        // Project back arcs first and place a breathing pearl between the passes.
        for(int pass=0;pass<2;pass++){
            if(pass==1){
                float core=16+4*cos(slow*2)+flow.energy*11;
                light(c,0,0,core*2.65f,core*2.65f,0,seal);
                brush.setShader(glass);brush.setAlpha(Math.round(seal*255));c.drawCircle(0,0,core,brush);
                light(c,-core*.3f,-core*.4f,core,core*.8f,0,seal);
            }
            for(int i=0;i<4;i++){
                float radius=87-i*10,tilt=.21f+.45f*(.5f+.5f*sin(slow*.98f+i*1.58f));
                float h=radius*tilt,angle=42*i+time*(i%2==0?15:-12)+16*sin(slow+i);
                c.save();c.rotate(angle);
                brush.setStyle(Paint.Style.STROKE);brush.setShader(threads);brush.setStrokeCap(Paint.Cap.ROUND);
                float opacity=seal*(pass==1?1:.44f);
                for(int k=0;k<3;k++){
                    float r=radius-k*2.6f,dy=h-k*1.83f;
                    brush.setAlpha(Math.round(opacity*(k==0?34:k==1?244:111)));
                    brush.setStrokeWidth(k==0?10:k==1?2.1f:.82f);
                    c.drawArc(-r,-dy,r,dy,pass==0?180:0,180,false,brush);
                }
                float a=time*(1+i*.14f)+i*1.86f;
                if((sin(a)>0)==(pass==1)){
                    float x=(radius-2.6f)*cos(a),y=(h-1.83f)*sin(a);
                    light(c,x,y,14,14,0,seal*(.71f+.29f*flow.energy));
                    brush.setShader(null);brush.setColor(ThemePalette.active.ink);brush.setAlpha(Math.round(250*seal));
                    c.drawCircle(x,y,2.6f,brush);
                }
                c.restore();
            }
        }
    }
}

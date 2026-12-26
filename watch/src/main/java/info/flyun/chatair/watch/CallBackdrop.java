package info.flyun.chatair.watch;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;

/** Full-bleed call illustration, independent of the interrupt target and captions. */
@SuppressLint("ViewConstructor") // Created only by CallPage with its active theme.
final class CallBackdrop extends View {
    private final HomeArt art;
    private final boolean radio,preview;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect bounds=new Rect();
    private final RadialGradient fire=new RadialGradient(0,0,1,
            new int[]{0xffffefa1,0xddff8a28,0x00ff4209},new float[]{0,.22f,1},Shader.TileMode.CLAMP);
    private final int captionBottom;
    private Shader captionShade,edgeFade,verticalFade;
    private long lastFrame;
    private float phase,level,answer,quiet;

    CallBackdrop(MainActivity ui){this(ui,false);}
    CallBackdrop(MainActivity ui,boolean preview){
        super(ui);
        this.preview=preview;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        art=ui.illustration;
        radio=ThemePalette.active.id==ThemePalette.ULTRAVIOLET;
        paint.setStrokeCap(Paint.Cap.ROUND);
        captionBottom=ui.px(150);
        art.loadCall(ui,this);
    }

    // Borrow the live orb's clock and its smoothed audio envelope. There is no
    // second frame loop to keep running in a menu, after hangup, or in eco mode.
    void update(OrbFlow flow,long now){
        if(now-lastFrame<33)return;
        lastFrame=now;
        phase=flow.phase;
        level=flow.energy;
        answer=flow.answer;
        quiet=flow.quiet;
        invalidate();
    }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        if(preview){
            // Keep the dial centred on the same part of the illustration in
            // the wide picker strip. Leave the edges clear for replay controls.
            bounds.set(0,0,378,496);
            int bg=ThemePalette.active.background;
            int clear=bg&0x00ffffff,soft=clear|0x49000000;
            edgeFade=new LinearGradient(0,0,w,0,new int[]{bg,clear,clear,bg},
                    new float[]{.21f,.34f,.66f,.79f},Shader.TileMode.CLAMP);
            verticalFade=new LinearGradient(0,0,0,h,new int[]{bg,soft,clear,clear,soft,bg},
                    new float[]{0,.065f,.14f,.86f,.935f,1},Shader.TileMode.CLAMP);
            return;
        }
        bounds.set(0,0,w,h);
        // On a shorter panel the scenery rises but the caption font is still width-based.
        float edge=h*150f/496;
        captionShade=edge+1>=captionBottom?null:new LinearGradient(0,edge-12,0,captionBottom+14,
                new int[]{0x000e0b09,0xcc0e0b09,0xcc0e0b09,0x000e0b09},
                new float[]{0,.25f,.75f,1},Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas){
        if(art.callPlate==null)return;
        int save=canvas.save();
        if(preview){
            float scale=getHeight()/228f;
            canvas.translate(getWidth()*.5f-189*scale,getHeight()*.5f-259*scale);
            canvas.scale(scale,scale);
        }
        paint.setAlpha(255);
        canvas.drawBitmap(art.callPlate,null,bounds,paint);
        if(!preview)canvas.scale(getWidth()/378f,getHeight()/496f);
        if(radio)receiver(canvas);else crucible(canvas);
        canvas.restoreToCount(save);
        if(preview){
            paint.setAlpha(255);paint.setShader(edgeFade);
            canvas.drawRect(0,0,getWidth(),getHeight(),paint);
            paint.setShader(verticalFade);
            canvas.drawRect(0,0,getWidth(),getHeight(),paint);
            paint.setShader(null);
        }else if(captionShade!=null){
            paint.setAlpha(255);paint.setShader(captionShade);
            canvas.drawRect(0,0,getWidth(),captionBottom+14,paint);
            paint.setShader(null);
        }
    }

    private void glow(Canvas c,float x,float y,float radius,float strength){
        int save=c.save();
        c.translate(x,y);
        c.scale(radius,radius);
        paint.setShader(fire);
        paint.setAlpha(Math.round(255*strength));
        c.drawCircle(0,0,1,paint);
        paint.setShader(null);
        c.restoreToCount(save);
    }

    private void receiver(Canvas c){
        float signal=level*(1-quiet);
        float pulse=.5f+.5f*Orbit.sin(2.7f*phase);
        // The two angled meters flank the tuner. The right needle lags the
        // first and follows the assistant more closely during playback.
        needle(c,65,1,.14f+.12f*pulse+.64f*signal);
        needle(c,313,-1,.18f+.055f*Orbit.sin(phase*3.8f)+.56f*signal+.14f*answer);
        glow(c,347,243,6+4*signal,(.22f+.48f*pulse+.27f*signal)*(1-.8f*quiet));
        glow(c,128,338,6+4*pulse,.38f+.32f*signal);
        glow(c,154,338,6+4*pulse,.38f+.32f*signal);
        glow(c,49,172,6+3*signal,(.16f+.55f*pulse*pulse+.25f*signal)*(1-.8f*quiet));
        paint.setColor(0xffffdf73);
        paint.setAlpha((int)(185*(1-quiet)));
        int bars=Math.round(2+16*signal);
        for(int i=0;i<bars;i++){
            float dx=4+3.42f*i;
            c.drawRect(189-dx-1.5f,381,189-dx,384,paint);
            c.drawRect(189+dx,381,189+dx+1.5f,384,paint);
        }
    }
    private void needle(Canvas c,float x,float skew,float value){
        float angle=(value-.5f)*1.86f+.115f*skew;
        float tipX=x+22*Orbit.sin(angle),tipY=386-20*Orbit.cos(angle);
        paint.setColor(0xff341210);paint.setStrokeWidth(2.6f);
        c.drawLine(x,386,tipX,tipY,paint);
        paint.setColor(0xffff5219);paint.setStrokeWidth(1.05f);
        c.drawLine(x,386,tipX,tipY,paint);
        paint.setColor(0xff150e0b);c.drawCircle(x,386,3.2f,paint);
        paint.setColor(0xffedac55);c.drawCircle(x,386,1.46f,paint);
    }

    private void crucible(Canvas c){
        float heat=(.49f+.13f*Orbit.sin(phase*2.3f)+.36f*level)*(1-.74f*quiet);
        glow(c,16,247,11+10*heat,heat);
        glow(c,362,247,11+10*heat,heat);
        glow(c,189,477,13+level*14,heat);
        // Gilded glints travel in opposite directions along the inner bevel.
        for(int i=0;i<2;i++){
            float a=phase*(i==0?.43f:-.33f)+i*2.7f;
            float x=189+99*Orbit.cos(a),y=259+99*Orbit.sin(a);
            glow(c,x,y,8+8*heat,.28f+.61f*heat);
        }
        for(int i=0;i<16;i++){
            float t=(phase*(.12f+.025f*(i%4))+i*.618034f)%1f;
            float x=189+(i%2==0?1:-1)*(68+i*6.6f+12*Orbit.sin(phase+i*3));
            float y=383-t*(155+14*(i%5));
            float flame=Orbit.sin(t*Orbit.PI)*heat;
            float radius=.75f+.39f*(i%3);
            paint.setColor(0xffffb54a);paint.setAlpha((int)(249*flame));
            c.drawCircle(x,y,radius,paint);
            if(i%3==2)glow(c,x,y,6,.83f*flame);
        }
    }
}

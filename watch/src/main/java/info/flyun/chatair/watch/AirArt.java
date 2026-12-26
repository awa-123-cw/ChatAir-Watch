package info.flyun.chatair.watch;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/** The activity owns the phase so the hero keeps its place across navigation. */
final class AirArt extends View {
    private static final float TAU = (float)(Math.PI*2);
    private static final int COUNT = 22;
    private final WatchUi ui;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path line = new Path(), silk = new Path();
    private final Matrix matrix = new Matrix();
    private final Shader fibers,glow,gleam,finish;
    private final ThemePalette palette;
    private final Rect visible = new Rect();
    private final Runnable tick = () -> { if (this.running) invalidate(); };
    private boolean running, retired;
    private long last, impulse = -2000;
    private float touchX = .5f, touchY = .5f;
    // Group adjacent contours into one stroke submission for each density band.
    private static final int[] BAND_END={22,19,16,6,3,1,0};
    private static final int[] ALPHA={220,172,112,67,112,172,220};

    AirArt(WatchUi ui) {
        super(ui);
        this.ui=ui;
        ThemePalette theme=palette=ThemePalette.active;
        finish=new LinearGradient(-62,-48,55,58,new int[]{theme.waveA,theme.waveLight,
                theme.waveB,theme.accent,theme.waveA},null,Shader.TileMode.CLAMP);
        fibers=new LinearGradient(-82,0,436,16,new int[]{theme.waveDark,theme.waveA,
                theme.waveLight,theme.waveB,theme.waveDark,theme.accent,theme.waveA,theme.waveDark},
                null,Shader.TileMode.CLAMP);
        glow=new RadialGradient(177,72,70,new int[]{0x82000000|(theme.backdrop&0x00ffffff),
                0x48000000|(theme.background&0x00ffffff),theme.background&0xffffff},null,Shader.TileMode.CLAMP);
        gleam=new RadialGradient(0,0,11,new int[]{0xafffffff,
                0x50000000|(theme.accent&0x00ffffff),theme.background&0xffffff},null,Shader.TileMode.CLAMP);
        setContentDescription("杞昏Е娉㈠舰");
        setClickable(true);
        // Resume the stored wave phase. Reserve the contact ripple for actual input.
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
            touchX=Math.max(0,Math.min(1,event.getX()/Math.max(1,getWidth())));
            touchY=Math.max(0,Math.min(1,event.getY()/Math.max(1,getHeight())));
        }
        return super.dispatchTouchEvent(event);
    }

    @Override public boolean performClick(){
        super.performClick();
        pulse(touchX,touchY);
        return true;
    }

    void pulse(float x,float y) {
        if(!running)return;
        touchX=x;
        touchY=y;
        impulse=ui.waveTime;
        removeCallbacks(tick);
        invalidate();
    }

    boolean moving() { return running; }

    void sync() {
        boolean active=!retired && isAttachedToWindow() && isShown() && hasWindowFocus()
                && getWindowVisibility()==VISIBLE && ui.waveEnabled && getLocalVisibleRect(visible);
        if(active==running)return;
        running=active;
        removeCallbacks(tick);
        last=SystemClock.uptimeMillis();
        invalidate();
    }

    void stop() {
        retired=true;
        running=false;
        removeCallbacks(tick);
    }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) { sync(); }
    @Override protected void onDetachedFromWindow() { stop(); super.onDetachedFromWindow(); }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if(ui!=null)sync();
    }

    static float sin(float angle){ return (float)Math.sin(angle); }
    private static float cubic(float a,float b,float c,float d,float t){
        float u=1-t;
        return u*u*u*a + 3*u*t*(u*b+t*c) + t*t*t*d;
    }

    @Override protected void onDraw(Canvas c) {
        if(running) {
            long now=getDrawingTime();
            ui.waveTime+=Math.max(0,Math.min(100,now-last));
            last=now;
        }
        drawWave(c,0);
        // One callback per displayed frame while visible. Keep this out of drawWave,
        // which is also called by the transition, preview and offline exporter.
        if(running){removeCallbacks(tick);postOnAnimation(tick);}
    }

    // Keep the original Beziers and their moving highlights throughout the first beat.
    // At straight=1 every control point projects onto the same horizontal axis.
    void drawWave(Canvas c,float straight) {
        if(palette.id!=ThemePalette.CURRENT){
            drawInstrument(c,straight);
            return;
        }
        float height=1-straight;
        // On disabled or power-saving starts show the full, stationary mark.
        long elapsed=ui.waveTime;
        float intro=ui.waveEnabled?Math.min(1,elapsed/980f):1;
        float emergence=1-(1-intro)*(1-intro)*(1-intro);
        float touch=ui.waveEnabled?(elapsed-impulse)/1100f:2;
        float pulse=touch>=0 && touch<1 ? sin(TAU*.5f*touch) : 0;
        float phase=(elapsed%56000)*TAU/5600;
        float drift=sin(phase*.7f);
        float shift=sin(phase);
        float sweep=sin(phase*1.3f+.4f);
        float swell=sin(phase*1.7f-.4f);
        float breath=breath(phase);
        float amplitude=.23f+.77f*emergence+.085f*sin(intro*TAU*.5f)+.135f*pulse+palette.breathe*breath*emergence;
        float crossing=176 + 23*shift + 11*drift + 35*(touchX-.5f)*pulse;
        float center=72 + 8*sweep + 9*pulse*sin(touch*TAU);
        float tipA=75+9*sin(phase*1.2f+.2f);
        float tipB=69+9*sin(phase*1.1f+2);
        float left=amplitude*(.86f+.145f*swell);
        float right=amplitude*(.85f-.14f*sin(phase*1.7f+.9f));
        c.scale(getWidth()/354f,getHeight()/144f);
        c.save();
        c.clipRect(0,0,354,144);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(glow);
        paint.setAlpha((int)(height*(194+25*drift+34*pulse)));
        c.drawRect(0,0,354,144,paint);
        matrix.setTranslate(65*drift+15*sweep,0);
        fibers.setLocalMatrix(matrix);
        for(int j=0;j<2;j++){
            float o=j==0 ? 1 : -1;
            float spread=1+.13f*breath(phase-.4f*j)+.23f*sin(phase*1.9f+2*j);
            float sparkle=(elapsed%6600)/6600f+.48f*j;
            sparkle-= (int)sparkle;
            sparkle-=.035f*sin(sparkle*TAU);
            if(j==1)sparkle=1-sparkle;
            float gx=0,gy=0;
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(fibers);
            int band=0;
            line.rewind();
            for(int i=COUNT;i>=0;i--){
                float k=i/(float)COUNT;
                float width=(k-.5f)*spread;
                float ax=55+14*drift*o, ay=tipA+o*left*(62-82*k+21*shift);
                float bx=crossing-97+56*k+12*sweep, by=center-o*left*(128-59*k+11*drift);
                float mx=crossing+width*46, my=center+o*width*(20+6*swell);
                float dx=crossing+90-48*k-11*drift, dy=center+o*right*(133-52*k-11*shift);
                float ex=267+52*k-14*sweep*o, ey=tipB-o*right*(64-78*k-23*drift);
                float a=tipA+o*width*6, b=tipB+o*width*7;
                a=72+(a-72)*height; b=72+(b-72)*height;
                my=72+(my-72)*height;
                ay=72+(ay-72)*height; by=72+(by-72)*height;
                dy=72+(dy-72)*height; ey=72+(ey-72)*height;
                if(straight>0 && i==COUNT/2){
                    // Thicken the two original wave spines before their curvature disappears.
                    float body=Orbit.smooth(straight,.035f,.76f)*(1-Orbit.smooth(straight,.82f,1));
                    silk.rewind();silk.moveTo(-5,a);
                    silk.cubicTo(ax,ay,bx,by,mx,my);silk.cubicTo(dx,dy,ex,ey,359,b);
                    paint.setStrokeWidth(18*body+1);paint.setAlpha((int)(46*body));c.drawPath(silk,paint);
                    paint.setStrokeWidth(7*body+1);paint.setAlpha((int)(149*body));c.drawPath(silk,paint);
                }
                line.moveTo(-5,a);
                line.cubicTo(ax,ay,bx,by,mx,my);
                line.cubicTo(dx,dy,ex,ey,359,b);
                if(i==BAND_END[band]){
                    paint.setStrokeWidth(i==0 ? 1.85f : i==COUNT ? 1.4f : 1.06f);
                    paint.setAlpha((int)(ALPHA[band++]*(j==0?1:.75f)*(.64f+.36f*emergence)*(1-straight*straight)));
                    c.drawPath(line,paint);
                    line.rewind();
                }
                // Evaluate the exact outer curve; the glint never drifts away from its strand.
                if(i==0){
                    float u=sparkle*2;
                    gx=u<1 ? cubic(-5,ax,bx,mx,u) : cubic(mx,dx,ex,359,u-1);
                    gy=u<1 ? cubic(a,ay,by,my,u) : cubic(my,dy,ey,b,u-1);
                }
            }
            glint(c,gx,gy,2.05f,height*Math.min(1,Math.min(sparkle,1-sparkle)*9));
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(palette.waveLight);
        for(int i=0;i<15;i++){
            float n=phase*(.8f+.3f*(i%3))+i*4.17f;
            float x=24+(i*79%301)+8*sin(n);
            float y=(i%2==0?20:103)+(i*57%22)+8*sin(n+1.7f);
            x+=(crossing-176)*.18f;
            y+=(center-72)*.23f;
            float dx=x-touchX*354,dy=y-touchY*144;
            float ripple=pulse*18/(35+(float)Math.hypot(dx,dy));
            x+=dx*ripple;y+=dy*ripple;
            paint.setAlpha((int)(height*(87+66*sin(n+.3f))));
            c.drawCircle(x,y,i%5==0?1.7f:1.04f,paint);
        }
        if(pulse>0 && straight==0) {
            float x=touchX*354, y=touchY*144;
            glint(c,x,y,2.9f,pulse);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.3f);
            paint.setColor(palette.waveLight);
            paint.setAlpha((int)(115*(1-touch)*(1-touch)));
            c.drawCircle(x,y,6+58*(1-(1-touch)*(1-touch)),paint);
        }
        c.restore();
    }

    private static float breath(float phase){return sin(phase-.32f*sin(phase));}
    private static float impulse(float t){
        if(t<=0 || t>=1)return 0;
        float tail=1-t;
        return 9.48f*t*tail*tail*tail;
    }
    private void drawInstrument(Canvas c,float straighten){
        if(straighten>=1)return;
        int save=c.save();
        long clock=ui.waveEnabled?ui.waveTime:1480;
        boolean porcelain=palette.id==ThemePalette.PORCELAIN;
        boolean electric=palette.id==ThemePalette.ULTRAVIOLET;
        int period=porcelain?8000:electric?4400:6000;
        float t=(clock%period)*TAU/period;
        float air=breath(t)*palette.breathe;
        float tap=ui.waveEnabled?(clock-impulse)/(800f*palette.motionScale):2;
        float kick=impulse(tap),unit=Math.min(getWidth(),getHeight())/152f;
        c.translate(getWidth()*.5f,getHeight()*.5f);
        c.scale(unit,unit);
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setShader(finish);
        if(porcelain){
            // Glaze catches light from a fixed direction while the two whorls open out of phase.
            float spin=(clock%64000)*360f/64000;
            float direction=(float)Math.atan2(touchY-.5f,touchX-.5f);
            for(int i=0;i<12;i++){
                boolean outer=i%2==0;
                float angle=spin+i*30+(outer?0:5*sin(t));
                float rad=angle*TAU/360;
                float lift=impulse(tap-.14f*(1-sin(rad-direction)));
                float reach=(outer?63:54)+5*breath(t-(outer?0:.55f))+5*lift;
                float light=sin(rad+2.3f);
                c.save();c.rotate(angle);c.scale(1-straighten*.74f,1-straighten*.73f);
                paint.setStyle(Paint.Style.FILL);paint.setAlpha((int)(53+15*light+22*lift));
                c.drawOval(-17,-reach,22,11,paint);
                paint.setStyle(Paint.Style.STROKE);paint.setAlpha((int)(135+62*light));paint.setStrokeWidth(1.2f);
                c.drawOval(-17,-reach,22,11,paint);c.restore();
            }
            paint.setStyle(Paint.Style.FILL);paint.setAlpha(42);c.drawCircle(0,0,20+air*25,paint);
            paint.setAlpha(240);c.drawCircle(0,0,12+air*16,paint);
        }else if(electric){
            // Sample the previous crest analytically so previews and live transitions agree.
            for(int i=-10;i<=10;i++){
                float x=i*9, falloff=1-.08f*Math.abs(i);
                float hit=impulse(tap-.028f*Math.abs(i-(touchX-.5f)*20));
                float h=spectrum(t,i,falloff)+hit*10;
                float cap=Math.max(h,spectrum(t-.22f,i,falloff))+7;
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(5.8f);
                paint.setAlpha((int)(165+85*falloff));
                c.drawLine(x,-h*(1-straighten),x,h*(1-straighten),paint);
                paint.setAlpha((int)((90+90*hit)*(1-straighten)));paint.setStrokeWidth(3);
                c.drawPoint(x,-cap,paint);c.drawPoint(x,cap,paint);
            }
        }else{
            float orbit=(clock%12000)*360f/12000+14*kick;
            c.scale(1-.75f*straighten,1-.75f*straighten);
            paint.setStyle(Paint.Style.STROKE);
            for(int i=0;i<60;i++){
                float tail=Math.max(0,1-((orbit+360-i*6)%360)/42);
                boolean major=i%5==0;
                paint.setStrokeWidth((major?1.8f:1)+tail);paint.setAlpha((int)((major?175:95)+80*tail));
                c.drawLine(0,-71,0,major?-62:-67,paint);c.rotate(6);
            }
            for(int i=0;i<8;i++){
                boolean outer=i%2==0;
                c.save();c.rotate(i*22.5f+(clock%48000)*360f/48000+(outer?0:10*sin(t)+14*kick));
                float w=23+8*sin(t+i*.37f),h=outer?55:48+air*30;
                paint.setAlpha(outer?215:157);paint.setStrokeWidth(outer?1.55f:1.2f);
                c.drawOval(-w,-h,w,h,paint);c.restore();
            }
            paint.setStrokeWidth(1);paint.setAlpha(140);c.drawCircle(0,0,13+air*10,paint);
            paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);c.drawCircle(0,0,8+air*7,paint);
            c.rotate(orbit);c.drawCircle(0,-59,4,paint);
        }
        paint.setShader(null);c.restoreToCount(save);
    }
    private float spectrum(float t,int i,float falloff){
        float crest=Math.max(0,sin(t-i*.24f));
        return 5+falloff*(25+32*palette.breathe*breath(t)+10*sin(2*t-i*.71f)+15*crest*crest*crest);
    }

    private void glint(Canvas c,float x,float y,float r,float strength) {
        int saved=c.save();
        c.translate(x,y);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(gleam);
        paint.setAlpha((int)(190*strength));
        c.drawCircle(0,0,11,paint);
        paint.setShader(null);
            paint.setColor(ThemePalette.active.ink);
        paint.setAlpha((int)(255*strength));
        c.drawCircle(0,0,r,paint);
        c.restoreToCount(saved);
    }

    /** All glyphs share a 32 by 32 optical grid. */
    static final class Icon extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final String name;
        private float lift;
        private float progress;

        // These transforms are local to the overlay's canvas. They cannot leak onto a live button.
        void drawFlight(Canvas c,float path,float accent) {
            progress=path;
            lift=accent;
            draw(c);
            lift=progress=0;
        }

        float angle(float t,float arc) {
            switch(name){
                case "gear": return 120*t+15*arc;
                case "atom": return -120*t;
                case "tools": return -16*arc;
                case "beaker": return 20*arc*(1-1.45f*t);
                case "edit": return -22*arc;
                case "send": return -30*arc;
                case "chats": return 10*arc;
                case "switch": return 180*t;
                case "keys": return -6*arc;
                default: return 0;
            }
        }
        private final Path path=new Path();
        Icon(Context context,String name,int color) {
            super(context);
            this.name=name;
            // Tiny static paths only. A first appearance through a changing clip should
            // not require a new GPU program for every kind of stroke.
            setLayerType(LAYER_TYPE_SOFTWARE,null);
            p.setColor(color);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.4f);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        private void stroke(Canvas c,float... points) {
            path.rewind(); path.moveTo(points[0],points[1]);
            for(int i=2;i<points.length;i+=2) path.lineTo(points[i],points[i+1]);
            c.drawPath(path,p);
        }
        @Override protected void onDraw(Canvas c) {
            c.scale(getWidth()/32f,getHeight()/32f);
            switch(name) {
                case "down":stroke(c,5,11,16,22,27,11);break;
                case "retry":
                    c.drawArc(5,5,27,27,42,286,false,p);
                    stroke(c,4,5,12,5,12,13);break;
                case "role":
                    c.drawCircle(16,10,6,p);c.drawArc(4,20,28,36,185,170,false,p);break;
                case "image":
                    c.drawRoundRect(3,4,29,28,5,5,p);
                    c.drawCircle(11,12,3,p);stroke(c,4,24,11,18,16,22,23,14,29,21);break;
                case "cross":stroke(c,7,7,25,25);stroke(c,25,7,7,25);break;
                case "mute":stroke(c,3,3,29,29);
                    c.drawArc(6,6,26,25,49,131,false,p);stroke(c,16,25,16,30);stroke(c,12,15,15,18);
                    stroke(c,12,6,15,3,19,4,21,7,21,14);break;
                case "end":
                    p.setStyle(Paint.Style.FILL);
                    path.rewind();path.moveTo(2,17);path.cubicTo(6,7,26,7,30,17);
                    path.lineTo(30,22);path.lineTo(23,22);path.lineTo(21,17);
                    path.lineTo(11,17);path.lineTo(9,22);path.lineTo(2,22);path.close();c.drawPath(path,p);break;
                case "keys":
                    c.drawRoundRect(1,5,31,27,5,5,p);
                    for(int i=0;i<4;i++) {
                        float shift=lift*2*sin(progress*TAU-i);
                        c.drawPoint(7+i*6,11+shift,p);
                        c.drawPoint(7+i*6,16+shift,p);
                    }
                    c.drawLine(10,21,22,21,p);break;
                case "minus":stroke(c,4,16,28,16);break;
                case "volume":
                    stroke(c,3,12,8,12,15,6,15,26,8,20,3,20,3,12);
                    c.drawArc(10,9,23,23,-52,104,false,p);
                    c.drawArc(6,4,29,28,-48,96,false,p);break;
                case "voice":
                    c.drawRoundRect(11,2-3*lift,21,20-3*lift,5,5,p);
                    c.drawArc(6,6,26,25,0,180,false,p);
                    c.drawLine(16,25,16,30,p);break;
                case "logo":
                    p.setStrokeWidth(3.8f);
                    for(int i=-2;i<=2;i++){
                        int r=13-5*Math.abs(i);
                        c.drawLine(16+6*i,16-r,16+6*i,16+r,p);
                    }break;
                case "back":stroke(c,20,5,9,16,20,27);break;
                case "chats":
                    c.translate(-1.6f*lift,-2.5f*lift);
                    c.drawRoundRect(3,4,25,20,5,5,p);
                    stroke(c,9,20,7,25,15,20);
                    c.translate(3.2f*lift,4.7f*lift);
                    stroke(c,29,12,29,23,26,26,22,26,23,30,16,26,13,26);break;
                case "pin":
                    stroke(c,15,2,30,17,25,18,19,24,18,29,3,14,8,13,14,7,15,2);
                    stroke(c,10,22,3,29);break;
                case "switch":
                    stroke(c,3,10,28,10,21,3);stroke(c,29,22,4,22,11,29);break;
                case "more":
                    p.setStrokeWidth(4.4f);
                    for(int x=6;x<=26;x+=10)c.drawPoint(x,16,p);
                    break;
                case "plus":stroke(c,16,4,16,28);stroke(c,4,16,28,16);break;
                case "check":stroke(c,4,17,12,25,28,7);break;
                case "trash":
                    stroke(c,4,8,28,8);stroke(c,12,7,12,4,20,4,20,7);
                    stroke(c,7,9,9,28,23,28,25,9);
                    stroke(c,13,14,13,22);stroke(c,19,14,19,22);break;
                case "tools":
                    for(int i=0;i<2;i++)for(int k=0;k<2;k++){
                        float d=(i==1 && k==0 ? 3.15f : 1.7f)*lift;
                        float x=3+15*i+(i*2-1)*d, y=3+15*k+(k*2-1)*d;
                        if(i+k==1&&i==1)c.drawCircle(x+5.5f,y+5.5f,5.5f,p);
                        else c.drawRoundRect(x,y,x+11,y+11,3,3,p);
                    }break;
                case "clock":
                    c.drawArc(3,3,29,29,191,335,false,p);
                    stroke(c,2,6,3,14,10,12);
                    stroke(c,16,9,16,17,21,20);break;
                case "gear":
                    c.drawCircle(16,16,5,p);
                    for(int i=0;i<6;i++){
                        c.drawArc(5,5,27,27,-16,32,false,p);
                        stroke(c,26.5f,19,27,22.4f,25,25,23.5f,24);
                        c.rotate(60,16,16);
                    }break;
                case "send":stroke(c,3,5,29,16,3,27,8,16,3,5);stroke(c,8,16,18,16);break;
                case "next":stroke(c,12,8,20,16,12,24);break;
                case "stop":p.setStyle(Paint.Style.FILL);c.drawRoundRect(6,6,26,26,4,4,p);break;
                case "beaker":
                    stroke(c,10,3,22,3);stroke(c,12,3,12,12,4,26,6,29,26,29,28,26,20,12,20,3);
                    stroke(c,9,19,23,19);c.drawPoint(15,24,p);break;
                case "atom":
                    for(int i=0;i<3;i++){c.drawOval(1,10,31,22,p);c.rotate(60,16,16);}
                    c.drawPoint(16,16,p); break;
                case "sum":stroke(c,25,8,25,5,6,5,16,16,6,27,25,27,25,24);break;
                case "edit":
                    stroke(c,5,21,21,5,27,11,11,27,4,28,5,21);
                    stroke(c,18,8,24,14);break;
                case "list":stroke(c,4,7,28,7);stroke(c,4,16,28,16);stroke(c,4,25,18,25);break;
                case "lang":
                    c.drawCircle(16,16,13,p);c.drawOval(10,3,22,29,p);
                    stroke(c,3,16,29,16);break;
            }
        }
    }
}

package info.flyun.chatair.watch;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/** The activity owns the phase so the hero keeps its place across navigation. */
final class AirArt extends View {
    private static final float TAU = (float)(Math.PI*2);
    private final WatchUi ui;
    private final VoiceEmblem emblem;
    private final OrbFlow flow=new OrbFlow();
    private final ThemePalette palette;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect visible = new Rect();
    private final Runnable tick = () -> { if (this.running) invalidate(); };
    private boolean running, retired;
    private long last, impulse = -2000;
    private float touchX = .5f, touchY = .5f;
    AirArt(WatchUi ui) {
        super(ui);this.ui=ui;palette=ThemePalette.active;
        emblem=new VoiceEmblem(palette,0,Orbit.DEFAULT);
        setContentDescription("实时通话");setClickable(true);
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

    void drawWave(Canvas c,float fold){
        long clock=ui.waveEnabled?ui.waveTime:1250L;
        float seconds=clock*.001f, t=seconds/palette.motionScale;
        float pulse=ui.waveEnabled?Math.max(0,1-(clock-impulse)/680f):0;
        float kick=pulse*pulse*sin(TAU*.5f*pulse);
        flow.phase=t*.82f+.37f;
        flow.energy=.14f+.1f*sin(1.7f*t)+kick;
        float lift=1+palette.breathe*.32f*sin(t*1.47f-.22f*sin(t*1.47f))+.09f*kick;
        float unit=Math.min(getWidth(),getHeight())/222f;
        int save=c.save();c.translate(getWidth()*.5f,getHeight()*.5f);
        c.scale(unit,unit);c.translate(18*kick*(touchX-.5f),18*kick*(touchY-.5f));
        if(palette.id==ThemePalette.EMBER){
            pen.setColor(palette.accent);pen.setStyle(Paint.Style.STROKE);
            for(int i=0;i<60;i++){
                boolean hour=i%5==0;pen.setStrokeWidth(hour?2.6f:1.3f);
                pen.setAlpha((int)((hour?184:85)+52*sin(t-i*TAU/60)));
                c.drawLine(0,-107,0,hour?-97:-103,pen);c.rotate(6);
            }
            lift*=.88f;
        }else if(palette.id==ThemePalette.ULTRAVIOLET){
            pen.setColor(palette.accent);pen.setStrokeWidth(2.4f);
            for(int side=-1;side<=1;side+=2)for(int i=0;i<8;i++){
                float y=i*15-55,x=side*(82+12*sin(i+3*t));
                pen.setAlpha(75+i*13);c.drawLine(x,y,x+side*(24+i%3*18),y-6*side,pen);
            }
        }
        c.scale(lift,lift);emblem.draw(c,flow,1-fold,1,kick);c.restoreToCount(save);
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

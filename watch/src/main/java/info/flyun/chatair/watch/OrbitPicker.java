package info.flyun.chatair.watch;

import android.animation.ValueAnimator;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.*;
import static info.flyun.chatair.watch.WatchUi.*;

/** The settings preview is silent. No call client, permissions or repeating timer. */
final class OrbitPicker {
    private final MainActivity ui;
    private final View[] styles=new View[Orbit.NAMES.length];
    private final View[] looks=new View[LiveOrb.LOOKS.length];
    private final String[] shortNames={"双弧","环抱","螺旋"};
    private FrameLayout frame;
    private AirArt mark;
    private LiveOrb orb;
    private ValueAnimator animator;
    private int selected,look;
    OrbitPicker(MainActivity ui){this.ui=ui;}
    void open(Runnable back){
        ui.page("通话动效","通话动效","logo",ACCENT,back);
        frame=new FrameLayout(ui);
        ui.content.addView(frame,ui.box(MATCH,176));
        mark=new AirArt(ui);
        mark.layout(0,0,ui.px(326),ui.px(110));
        selected=Orbit.style(ui.db.prefs.getInt("orbit",Orbit.DEFAULT));
        look=LiveOrb.look(ui.db.prefs.getInt("orbLook",LiveOrb.FLOW));
        LinearLayout balls=ui.row();
        for(int index=0;index<looks.length;index++){
            int i=index;
            TextView b=ui.label(LiveOrb.LOOKS[i],21,INK,true);
            b.setGravity(Gravity.CENTER);looks[i]=b;
            ui.click(b,"球体 "+LiveOrb.LOOKS[i],PANEL,29,()->{
                look=i;ui.db.prefs.edit().putInt("orbLook",i).apply();play(true);
            });
            if(i!=0)ui.gap(balls,8);
            balls.addView(b,ui.weight(60));
        }
        ui.content.addView(balls,ui.box(MATCH,60));
        ui.space(15);
        LinearLayout line=ui.row();
        for(int index=0;index<styles.length;index++){
            int i=index;
            TextView b=ui.label(shortNames[i],22,INK,true);
            b.setGravity(Gravity.CENTER);
            styles[i]=b;
            ui.click(b,Orbit.NAMES[i],PANEL,34,()->{
                selected=i;
                ui.db.prefs.edit().putInt("orbit",selected).apply();
                play(false);
            });
            if(i!=0)ui.gap(line,8);
            line.addView(b,ui.weight(64));
        }
        ui.content.addView(line,ui.box(MATCH,64));
        TextView tip=ui.para("",20,MUTED);
        tip.setGravity(Gravity.CENTER);
        frame.setContentDescription("重播通话动效");
        frame.setOnClickListener(v->play(false));
        ui.onLeave=this::stop;
        ui.effectsChanged=()->{
            if(!ui.waveEnabled || !ui.hasWindowFocus()){
                stop();if(orb!=null)orb.sample(1,0);
            }
            tip.setText(!ui.waveEnabled?"动效已暂停，仍可选择样式":"上排选装饰，下排选入场\n轻触图案重播");
        };
        ui.motion.afterTitle(()->frame.post(()->{if(frame.isAttachedToWindow() && ui.content==frame.getParent())play(false);}));
        ui.effectsChanged.run();
    }
    private void stop(){
        if(animator!=null){animator.cancel();animator=null;}
    }
    private void mark(View[] options,int choice){
        for(int i=0;i<options.length;i++){
            options[i].setSelected(i==choice);
            options[i].setBackground(Glass.surface(ui,i==choice?SELECTED:PANEL,30));
            ((TextView)options[i]).setTextColor(i==choice?ACCENT:INK);
        }
    }
    private void play(boolean settled){
        stop();mark(styles,selected);mark(looks,look);
        LiveOrb old=orb;
        boolean blend=settled && ui.waveEnabled && old!=null;
        while(frame.getChildCount()>(blend?1:0))frame.removeViewAt(0);
        float y=frame.getHeight()*.5f;
        orb=new LiveOrb(ui,mark,new RectF(0,y-ui.px(55),frame.getWidth(),y+ui.px(55)),selected,true,look);
        orb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        frame.addView(orb,new FrameLayout.LayoutParams(MATCH,MATCH));
        if(!ui.waveEnabled){orb.sample(1,0);return;}
        if(blend){
            old.animate().cancel();old.animate().alpha(0).setDuration(215).withEndAction(()->frame.removeView(old)).start();
            orb.setAlpha(0);orb.animate().alpha(1).setDuration(220).start();
        }
        int end=3200;
        int entrance=VoiceEmblem.entryMillis();
        int start=settled?0:-410-entrance;
        if(!settled){orb.previewConnection(start);orb.sample(0,0);}
        animator=ValueAnimator.ofFloat(start,end);
        animator.setInterpolator(new LinearInterpolator());
        animator.setDuration(end-start);
        animator.addUpdateListener(a->{
            float ms=(float)a.getAnimatedValue();
            if(settled)orb.sample(1,ms*.001f);
            else if(ms < -410)orb.sample((ms-start)/entrance,0);
            else orb.previewConnection(ms);
        });
        animator.start();
    }
}

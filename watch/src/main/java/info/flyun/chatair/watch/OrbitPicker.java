package info.flyun.chatair.watch;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import static info.flyun.chatair.watch.WatchUi.*;

/** A finite, silent replay of the current theme's call. No microphone or network session. */
final class OrbitPicker {
    private enum Replay { FULL, ENTRY, LOOK }
    private final MainActivity ui;
    private final CallDesign design=CallDesign.active();
    private final Choice[] looks=new Choice[design.looks.length],entries=new Choice[design.entries.length];
    private final int corner=design.theme==ThemePalette.EMBER?13:design.theme==ThemePalette.ULTRAVIOLET?6:28;
    private FrameLayout frame,stage;
    private CallBackdrop scene;
    private AirArt mark;
    private LiveOrb orb;
    private TextView lookNote,entryNote,status;
    private LinearLayout replay;
    private ValueAnimator animator;
    private int entry,look;

    OrbitPicker(MainActivity ui){this.ui=ui;}

    void open(Runnable back){
        LinearLayout title=ui.page("通话动效","通话动效","logo",ACCENT,back);
        title.addView(ui.label(ThemePalette.active.name,19,MUTED,false),ui.box(WRAP,MATCH));
        look=design.look(ui.db.prefs);
        entry=design.entry(ui.db.prefs);
        ui.content.setPadding(ui.px(16),0,ui.px(16),ui.px(14));
        frame=new FrameLayout(ui);
        ui.content.addView(frame,ui.box(MATCH,148));
        if(ui.illustration!=null){
            scene=new CallBackdrop(ui,true);
            frame.addView(scene,new FrameLayout.LayoutParams(MATCH,MATCH));
        }
        stage=new FrameLayout(ui);
        frame.addView(stage,new FrameLayout.LayoutParams(MATCH,MATCH));
        status=ui.label("预览",19,MUTED,false);
        status.setGravity(Gravity.CENTER);
        frame.addView(status,new FrameLayout.LayoutParams(ui.px(84),MATCH,Gravity.START));
        replay=ui.row();replay.setGravity(Gravity.CENTER);
        replay.addView(ui.icon("retry",ACCENT),ui.box(22,22));
        ui.gap(replay,5);
        replay.addView(ui.label("重播",19,ACCENT,true));
        frame.addView(replay,new FrameLayout.LayoutParams(ui.px(84),MATCH,Gravity.END));
        frame.setContentDescription("重播通话动效");
        frame.setOnClickListener(v->play(Replay.FULL));
        lookNote=section("通话样式",looks,2);
        ui.space(6);
        entryNote=section("接通动作",entries,3);
        markChoices();
        ui.onLeave=this::stop;
        ui.effectsChanged=()->{
            boolean enabled=ui.waveEnabled && ui.hasWindowFocus();
            frame.setEnabled(enabled);
            replay.setVisibility(enabled?View.VISIBLE:View.INVISIBLE);
            if(!enabled){
                stop();
                if(orb!=null){orb.connecting(false);orb.sample(1,0);}
                status.setText("已暂停");
            }else if(animator==null)status.setText("预览");
        };
        ui.motion.afterTitle(()->frame.post(()->{
            if(frame.isAttachedToWindow() && ui.content==frame.getParent() && orb==null)play(Replay.FULL);
        }));
        ui.effectsChanged.run();
    }

    private TextView section(String name,Choice[] choices,int columns){
        LinearLayout heading=ui.row();
        heading.setPadding(ui.px(6),0,ui.px(6),0);
        heading.addView(ui.label(name,21,INK,true),ui.weight(MATCH));
        TextView note=ui.label("",18,MUTED,false);
        heading.addView(note,ui.box(WRAP,MATCH));
        ui.content.addView(heading,ui.box(MATCH,39));
        for(int start=0;start<choices.length;start+=columns){
            if(start>0)ui.space(8);
            LinearLayout row=ui.row();
            for(int i=start;i<start+columns;i++){
                if(i!=start)ui.gap(row,10);
                choices[i]=new Choice(name,choices==looks,i);
                row.addView(choices[i].button,ui.weight(52));
            }
            ui.content.addView(row,ui.box(MATCH,52));
        }
        return note;
    }

    private final class Choice {
        final LinearLayout button=ui.row();
        final TextView label;
        final View check=ui.icon("check",ACCENT);
        final boolean hasThumbnail;
        Choice(String name,boolean isLook,int index){
            hasThumbnail=isLook;
            String option=(isLook?design.looks:design.entries)[index];
            button.setGravity(Gravity.CENTER);
            if(isLook){
                // A static sample, using the same paths and materials as the live mark.
                VoiceEmblem emblem=new VoiceEmblem(ui,index,0);
                OrbFlow flow=new OrbFlow();
                flow.preview(.86f);
                button.addView(new View(ui){
                    @Override protected void onDraw(Canvas c){
                        int save=c.save();
                        c.translate(getWidth()*.5f,getHeight()*.5f);
                        float scale=getHeight()/230f;
                        c.scale(scale,scale);
                        emblem.draw(c,flow,1,1,0);
                        c.restoreToCount(save);
                    }
                },ui.box(44,44));
                ui.gap(button,10);
            }
            label=ui.label(option,22,INK,true);
            button.addView(label);
            LinearLayout.LayoutParams tick=ui.box(19,19);
            tick.leftMargin=ui.px(8);
            button.addView(check,tick);
            ui.click(button,name+" "+option,PANEL,corner,()->{
                if(isLook)look=index;else entry=index;
                ui.db.prefs.edit().putInt(isLook?design.lookKey:design.entryKey,index).apply();
                markChoices();
                play(isLook?Replay.LOOK:Replay.ENTRY);
            });
        }
        void mark(boolean selected){
            check.setVisibility(selected?View.VISIBLE:hasThumbnail?View.INVISIBLE:View.GONE);
            if(button.isSelected()==selected)return;
            button.setSelected(selected);
            button.setBackground(Glass.surface(ui,selected?SELECTED:PANEL,corner));
            label.setTextColor(selected?ACCENT:INK);
        }
    }
    private void markChoices(){
        for(int i=0;i<looks.length;i++)looks[i].mark(i==look);
        for(int i=0;i<entries.length;i++)entries[i].mark(i==entry);
        lookNote.setText(design.lookNotes[look]);
        entryNote.setText(design.entryNotes[entry]);
    }
    private void stop(){
        if(animator!=null){animator.cancel();animator=null;}
        if(orb!=null){
            while(stage.getChildCount()>1){
                stage.getChildAt(0).animate().cancel();
                stage.removeViewAt(0);
            }
            orb.animate().cancel();orb.setAlpha(1);
        }
    }
    private void play(Replay replay){
        stop();
        boolean settled=replay==Replay.LOOK;
        boolean enabled=ui.waveEnabled && ui.hasWindowFocus();
        if(orb==null || replay!=Replay.FULL){
            LiveOrb old=orb;
            boolean blend=settled && enabled && old!=null;
            if(!blend)stage.removeAllViews();
            if(mark==null || settled){
                mark=new AirArt(ui);
                mark.layout(0,0,ui.px(326),ui.px(126));
            }
            float y=frame.getHeight()*.5f;
            RectF source=new RectF(0,y-ui.px(63),frame.getWidth(),y+ui.px(63));
            orb=new LiveOrb(ui,mark,source,entry,true,look);
            orb.backdrop=scene;
            orb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            stage.addView(orb,new FrameLayout.LayoutParams(MATCH,MATCH));
            if(blend){
                old.animate().alpha(0).setDuration(160).withEndAction(()->stage.removeView(old)).start();
                orb.setAlpha(0);orb.animate().alpha(1).setDuration(180).start();
            }
        }
        if(!enabled){
            orb.connecting(false);orb.sample(1,0);
            status.setText("已暂停");return;
        }
        // A style tap shows its voice response immediately. An action tap
        // starts at the waiting pose. Replay includes the handoff from home.
        int start=settled?0:replay==Replay.FULL?-LiveOrb.PREVIEW_WAIT-VoiceEmblem.entryMillis():-420;
        int end=OrbFlow.PREVIEW_MS+(settled?0:orb.duration);
        animator=ValueAnimator.ofFloat(start,end);
        animator.setInterpolator(new LinearInterpolator());
        animator.setDuration(end-start);
        animator.addUpdateListener(a->{
            float ms=(float)a.getAnimatedValue();
            if(settled)orb.sample(1,ms*.001f);
            else orb.previewConnection(ms);
            float voice=ms-(settled?0:orb.duration);
            String phase=ms<0?"连接中":voice<0?"接通中":voice>=OrbFlow.PREVIEW_MS?"预览":orb.previewStatus();
            if(!phase.contentEquals(status.getText()))status.setText(phase);
        });
        animator.start();
    }
}

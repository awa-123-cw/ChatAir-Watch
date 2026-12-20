package info.flyun.chatair.watch;

import android.content.res.ColorStateList;
import android.media.AudioManager;
import android.view.*;
import android.widget.*;
import static info.flyun.chatair.watch.WatchUi.*;

/** The crown follows the last row touched. Stream changes always require an explicit gesture. */
@android.annotation.SuppressLint("ViewConstructor")
final class CallVolume extends LinearLayout implements CrownController.Selection {
    private final MainActivity ui;
    private final MossLive call;
    private final AudioManager audio;
    private final int stream;
    private final Runnable dismiss;
    private final Row assistant,system;
    private Row active;
    private boolean dragging,available,boost,confirmed;
    private int min,max,level;
    private volatile boolean closed;
    private final Runnable refresh=()->readSystem(-1);

    CallVolume(MainActivity ui,MossLive call,Runnable dismiss){
        super(ui);this.ui=ui;this.call=call;this.dismiss=dismiss;
        audio=ui.getSystemService(AudioManager.class);stream=call.stream();
        setOrientation(VERTICAL);setClickable(true);setGravity(Gravity.CENTER);
        setBackground(Glass.surface(ui,PANEL,40));
        setPadding(ui.px(12),ui.px(4),ui.px(12),ui.px(4));
        assistant=new Row("助手音量");system=new Row("系统音量");
        active=assistant;
        showLevel();
    }
    private final class Row implements SeekBar.OnSeekBarChangeListener {
        final LinearLayout line;
        final TextView title;
        final SeekBar slider;
        final View less,more;
        Row(String name){
            line=ui.row();line.setGravity(Gravity.CENTER);
            less=ui.iconButton("降低"+name,"minus",INK,PANEL2,()->{select();step(1);});
            more=ui.iconButton("提高"+name,"plus",INK,PANEL2,()->{select();step(-1);});
            line.addView(less,ui.box(50,50));
            LinearLayout middle=ui.col();middle.setGravity(Gravity.CENTER);
            title=ui.label("",20,INK,true);title.setGravity(Gravity.CENTER);title.setSingleLine();
            title.setContentDescription("调节"+name);
            title.setOnClickListener(v->select());
            middle.addView(title,ui.box(MATCH,30));
            slider=new SeekBar(ui);slider.setContentDescription(name);
            slider.setPadding(ui.px(18),0,ui.px(18),0);
            slider.setProgressBackgroundTintList(ColorStateList.valueOf(OUTLINE));
            slider.setOnSeekBarChangeListener(this);
            middle.addView(slider,ui.box(MATCH,38));
            line.addView(middle,ui.weight(68));line.addView(more,ui.box(50,50));
            addView(line,ui.box(MATCH,68));
        }
        void draw(String label,int value,int top,boolean enabled){
            int color=active==this?ACCENT:enabled?INK:MUTED;
            title.setText(label);title.setTextColor(color);
            slider.setProgressTintList(ColorStateList.valueOf(color));
            slider.setThumbTintList(ColorStateList.valueOf(color));
            slider.setMax(top);slider.setProgress(value);
            slider.setEnabled(enabled);title.setEnabled(enabled);
            less.setEnabled(enabled);more.setEnabled(enabled);
            less.setAlpha(!enabled||value<=0?.32f:1);more.setAlpha(!enabled||value>=top?.32f:1);
        }
        void select(){
            if(closed || dragging || this==system && !available)return;
            active=this;showLevel();extend();
        }
        public void onProgressChanged(SeekBar v,int value,boolean user){
            if(!user || closed)return;
            active=this;change(value);
        }
        public void onStartTrackingTouch(SeekBar v){
            active=this;dragging=true;removeCallbacks(dismiss);
        }
        public void onStopTrackingTouch(SeekBar v){
            dragging=false;save();showLevel();extend();
        }
    }
    private void showLevel(){
        boost=call.speakerControls();confirmed=call.canBoost();
        int index=LiveGain.nearest(call.outputGain(),boost),top=LiveGain.steps(boost);
        String output=!boost?"外接":!confirmed?"待外放":index>6?"外放增强":"助手";
        if(index==0)output="助手静音";
        assistant.draw(output+"  "+index+"/"+top,index,top,true);
        String channel=call.media?"媒体":"通话";
        String label=available?channel+(level==0?"静音":"音量")+"  "+level+"/"+max:
                request==0?"读取"+channel+"音量…":channel+"音量不可调";
        system.draw(label,Math.max(0,level-min),Math.max(0,max-min),available);
    }
    private void change(int index){
        if(closed)return;
        if(active==system){
            if(!available)return;
            level=min+index;readSystem(level);
        }else{
            if(boost!=call.speakerControls()){showLevel();return;}
            if(boost)call.gain=LiveGain.percent(index,true);
            else call.otherGain=LiveGain.percent(index,false);
            if(!dragging)save();
        }
        showLevel();extend();
    }
    private void save(){
        if(active!=assistant)return;
        if(boost)ui.db.prefs.edit().putInt("live.speakerGain",call.gain).apply();
        else if(call.otherGain>=0)ui.db.prefs.edit().putInt("live.otherGain",call.otherGain).apply();
    }
    private void extend(){
        removeCallbacks(dismiss);
        if(!dragging&&!closed)postDelayed(dismiss,3500);
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();extend();readSystem(-1);
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if(ui.waveEnabled){
            setAlpha(0);setTranslationY(ui.px(18));setScaleX(.91f);setScaleY(.91f);
            animate().alpha(1).translationY(0).scaleX(1).scaleY(1).setDuration(190)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
    }
    void close(){
        closed=true;if(dragging)save();
        assistant.slider.setOnSeekBarChangeListener(null);system.slider.setOnSeekBarChangeListener(null);
        animate().cancel();removeCallbacks(refresh);removeCallbacks(dismiss);
    }
    @Override public void step(int delta){
        if(delta==0 || closed || dragging)return;
        SeekBar slider=active.slider;
        int value=Math.max(0,Math.min(slider.getMax(),slider.getProgress()-delta));
        if(value!=slider.getProgress())change(value);else extend();
    }
    @Override public void confirm(){dismiss.run();}
    @Override public void cancelTimer(){}
    private int request;
    private void readSystem(int set){
        if(closed)return;
        removeCallbacks(refresh);
        int ticket=++request;
        ui.background(()->{
            if(closed||call.closed())return;
            try{
                boolean locked=audio.isVolumeFixed();
                int lo=android.os.Build.VERSION.SDK_INT>=28?audio.getStreamMinVolume(stream):0;
                int hi=audio.getStreamMaxVolume(stream);
                if(!locked && set>=lo && set<=hi)audio.setStreamVolume(stream,set,0);
                int actual=audio.getStreamVolume(stream);
                ui.main.post(()->display(ticket,!locked && hi>lo,lo,actual,hi));
            }catch(RuntimeException unsupported){ui.main.post(()->display(ticket,false,0,0,0));}
        });
    }
    private void display(int ticket,boolean adjustable,int low,int actual,int high){
        if(closed || ticket!=request)return;
        boolean changed=available!=adjustable || min!=low || max!=high || level!=actual;
        available=adjustable;min=low;level=actual;max=high;
        if(!available)active=assistant;
        if(!dragging && (ticket==1 || changed || boost!=call.speakerControls() || confirmed!=call.canBoost()))
            showLevel();
        postDelayed(refresh,400);
    }
}

package info.flyun.chatair.watch;

import android.animation.*;
import android.graphics.RectF;
import android.media.AudioManager;
import android.view.*;
import android.view.animation.LinearInterpolator;
import android.widget.*;
import static info.flyun.chatair.watch.WatchUi.*;

final class CallPage {
    private final MainActivity ui;
    private LiveOrb orb;
    private FrameLayout overlay;
    private TextView title;
    private LiveCaptions caption;
    private LinearLayout bar;
    private AirArt source;
    private ValueAnimator transition;
    private float progress;
    private MossLive session;
    private LinearLayout voicePanel;
    private LiveVoicePicker picker;
    private String requestedId,requestedName;
    private boolean closing;
    private Runnable originalBack;
    private final Runnable timeout=()->{if(this.session!=null&&!this.session.ready)this.session.fail("连接超时，请重试");};
    private Route route;
    private CallVolume volume;
    private int oldVolumeStream;
    private android.graphics.drawable.ColorDrawable dimmer;
    CallPage(MainActivity ui){this.ui=ui;}

    /** Audio service binder calls may stall for several display periods. Acquire and release
     * on the same serial worker, with a distinct listener for each call, including retries. */
    private final class Route implements AudioManager.OnAudioFocusChangeListener {
        private final MossLive client;
        private AudioManager manager;
        private boolean focused;
        private CallOutput output;
        Route(MossLive client){this.client=client;}
        @Override public void onAudioFocusChange(int change){
            if(change<0)ui.main.post(()->{if(session==client)client.fail("音频被其他应用占用");});
        }
        void start(){
            if(client.closed())return;
            try{
                manager=(AudioManager)ui.getSystemService(android.content.Context.AUDIO_SERVICE);
                focused=manager.requestAudioFocus(this,client.stream(),AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                        ==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
                if(!focused){client.fail("音频被其他应用占用");return;}
                if(client.closed())return;
                output=new CallOutput(ui,client,manager);output.start();
                String base=ui.db.base("live");
                client.start(base,ui.db.readKey("live",base));
            }catch(Exception failure){client.fail("请检查通话设置和密钥");}
        }
        void release(){
            if(!focused)return;
            if(output!=null)output.close();
            try{manager.abandonAudioFocus(this);}catch(RuntimeException ignored){}
            focused=false;
        }
    }
    private FrameLayout.LayoutParams center(int w,int h,int gravity,int margin){
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(w<0?w:ui.px(w),h<0?h:ui.px(h),gravity|Gravity.CENTER_HORIZONTAL);
        if(gravity==Gravity.TOP)lp.topMargin=ui.px(margin);else lp.bottomMargin=ui.px(margin);
        return lp;
    }
    void open(){
        if(overlay!=null||ui.art==null)return;
        ui.motion.finish();ui.crown.stop();ui.crown.bind(null);
        if(ui.db.hasKey("live"))ui.background(MossLive::prepare);
        originalBack=ui.back;ui.back=this::hang;
        source=ui.art;
        dimmer=new android.graphics.drawable.ColorDrawable(ThemePalette.active.overlay);
        int[] a=new int[2],r=new int[2];source.getLocationInWindow(a);ui.root.getLocationInWindow(r);
        int x=a[0]-r[0],y=a[1]-r[1];
        overlay=new FrameLayout(ui);overlay.setOnClickListener(v->closeVolume());
        orb=new LiveOrb(ui,source,new RectF(x,y,x+source.getWidth(),y+source.getHeight()));
        orb.connecting(true); // Before the first overlay draw, including permission wait.
        orb.setOnClickListener(v->{
            if(volume!=null)closeVolume();
            if(session!=null && session.interrupt()){
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                orb.pulse();
            }
        });
        if(ui.illustration!=null){
            // Keep the background stationary when the volume panel scales the orb.
            orb.backdrop=new CallBackdrop(ui);
            overlay.addView(orb.backdrop,new FrameLayout.LayoutParams(MATCH,MATCH));
        }
        overlay.addView(orb,new FrameLayout.LayoutParams(MATCH,MATCH));
        title=ui.label("正在连接",26,ACCENT,true);title.setGravity(Gravity.CENTER);
        caption=new LiveCaptions(ui);caption.notice(ui.getString(R.string.moss_title));
        // A D-pad style crown can put the full-screen interrupt target into keyboard
        // focus. Its default rectangular highlight would tint the entire call.
        if(android.os.Build.VERSION.SDK_INT>=26){
            overlay.setDefaultFocusHighlightEnabled(false);
            orb.setDefaultFocusHighlightEnabled(false);
            caption.setDefaultFocusHighlightEnabled(false);
        }
        if(android.os.Build.VERSION.SDK_INT>=24){
            title.forceHasOverlappingRendering(false);
            caption.forceHasOverlappingRendering(false);
        }
        overlay.addView(title,center(318,39,Gravity.TOP,12));
        overlay.addView(caption,center(333,96,Gravity.TOP,54));
        ui.crown.bind(caption);ui.configureCrown();
        bar=ui.row();bar.setGravity(Gravity.CENTER);
        bar.setClipChildren(false);bar.setClipToPadding(false);
        overlay.addView(bar,center(330,79,Gravity.BOTTOM,24));
        ui.root.addView(overlay,new FrameLayout.LayoutParams(MATCH,MATCH));
        ui.layout.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        source.setVisibility(View.INVISIBLE);source.sync();
        dimmer.setAlpha(0);ui.layout.setForeground(dimmer);
        ui.effectsChanged=()->{
            if(orb!=null)orb.active(voicePanel==null && ui.waveEnabled && ui.hasWindowFocus());
            if(!ui.waveEnabled && transition!=null)transition.end();
        };
        orb.active(ui.waveEnabled);
        controls();
        // Start the connection in parallel with the visual handoff. Even a fast
        // server must wait for the home artwork to settle into the compact orb.
        move(0);
        morph(1,()->{
            if(session!=null && session.ready && !session.closed())orb.connected();
        });
        start();
    }
    private void move(float value){
        progress=value;
        float reveal=LiveOrb.ease(value,.32f,.84f);
        float lift=LiveOrb.ease(value,.46f,.96f);
        int theme=ThemePalette.active.id;
        boolean comic=theme==ThemePalette.ULTRAVIOLET, brass=theme==ThemePalette.EMBER;
        float rebound=1-lift-(comic?.25f:brass?.11f:.06f)*(float)Math.sin(3.14159f*lift);
        float fade=LiveOrb.ease(value,.03f,.54f);
        if(orb.backdrop!=null)orb.backdrop.setAlpha(fade);
        dimmer.setAlpha(Math.round(255*fade));
        ui.layout.setVisibility(fade==1?View.INVISIBLE:View.VISIBLE);
        float dim=1-.78f*fade;
        if(ui.root.light!=dim){ui.root.light=dim;ui.root.invalidate();}
        orb.move(value);title.setAlpha(reveal);caption.setAlpha(reveal);
        title.setTranslationY((1-reveal)*ui.px(-15));bar.setTranslationY(rebound*ui.px(49));
        bar.setScaleX(.90f+.10f*lift+.041f*(float)Math.sin(Math.PI*lift));
        caption.setTranslationY((1-reveal)*ui.px(12));
        for(int i=0;i<bar.getChildCount();i++){
            View child=bar.getChildAt(i);
            float position=2f*i/Math.max(1,bar.getChildCount()-1);
            float local=LiveOrb.ease(value,.43f+position*.045f,.89f+position*.055f);
            float arc=(float)Math.sin(local*Math.PI);
            child.setAlpha(local);
            child.setEnabled(!closing && (local>.75f || i==bar.getChildCount()-1));
            child.setTranslationY(ui.px(20)*(1-local)-ui.px(9)*arc);
            child.setTranslationX((1-local)*ui.px(comic?36:brass?(i-1)*18:0));
            child.setRotation(arc*(comic?-12:brass?22:0));
        }
    }
    private void morph(float end,Runnable done){
        if(transition!=null){transition.removeAllListeners();transition.cancel();transition=null;}
        if(!ui.waveEnabled || Math.abs(end-progress)<.02f){move(end);done.run();return;}
        transition=ValueAnimator.ofFloat(progress,end);
        transition.setInterpolator(new LinearInterpolator());
        int duration=VoiceEmblem.entryMillis();
        transition.setDuration(Math.round((end>0?duration:duration*.73f)
                *Math.abs(end-progress)));
        // ValueAnimator already uses the display clock. Update once on every delivered frame.
        transition.addUpdateListener(a->move((float)a.getAnimatedValue()));
        transition.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator ignored){transition=null;done.run();}
        });
        transition.start();
    }
    private void toggleVolume(){
        if(volume!=null){closeVolume();return;}
        if(closing || session==null || session.closed())return;
        volume=new CallVolume(ui,session,this::closeVolume);
        int top=overlay.getHeight()/2-ui.px(12);
        FrameLayout.LayoutParams lp=center(314,146,Gravity.TOP,0);lp.topMargin=top;
        overlay.addView(volume,lp);
        float centre=orb.getHeight()*.522f;
        orb.setPivotY(centre);
        float space=top-ui.px(150);
        sizeOrb(Math.min(.36f,Math.max(.24f,space/ui.px(236))),top-space*.5f-centre);
        ui.crown.select(volume);ui.back=this::closeVolume;
        volume.announceForAccessibility("上排调助手音量，下排调系统音量，表冠跟随选中行");
    }
    private void sizeOrb(float scale,float translation){
        orb.animate().cancel();
        if(ui.waveEnabled && !closing){
            orb.animate().scaleX(scale).scaleY(scale).translationY(translation).setDuration(225)
                    .setUpdateListener(a->{if(orb!=null)orb.invalidate();})
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
        }else{
            orb.setScaleX(scale);orb.setScaleY(scale);orb.setTranslationY(translation);orb.invalidate();
        }
    }
    private void closeVolume(){
        if(volume==null)return;
        CallVolume panel=volume;volume=null;panel.close();
        FrameLayout host=overlay;
        if(ui.waveEnabled && !closing){
            panel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            panel.animate().alpha(0).translationY(ui.px(16)).scaleX(.94f).scaleY(.94f)
                    .setDuration(145).withEndAction(()->host.removeView(panel)).start();
        }else host.removeView(panel);
        sizeOrb(1,0);ui.crown.bind(caption);ui.back=this::hang;
    }
    private void pickVoice(){
        closeVolume();
        if(closing || voicePanel!=null)return;
        if(session==null || !session.ready){ui.notice("接通后可切换音色");return;}
        voicePanel=ui.col();voicePanel.setClickable(true);
        voicePanel.setBackgroundColor(0xfa000000|(ThemePalette.active.background&0x00ffffff));
        voicePanel.setPadding(ui.px(23),ui.px(12),ui.px(23),ui.px(12));
        LinearLayout top=ui.row();
        top.addView(ui.label("通话音色",25,INK,true),ui.weight(MATCH));
        top.addView(ui.iconButton("关闭音色选择","cross",SOFT,PANEL,this::closePicker),ui.box(58,58));
        voicePanel.addView(top,ui.box(MATCH,62));
        ScrollView scroll=new ScrollView(ui);
        LinearLayout options=ui.col();scroll.addView(options,new ScrollView.LayoutParams(MATCH,WRAP));
        voicePanel.addView(scroll,new LinearLayout.LayoutParams(MATCH,0,1));
        picker=new LiveVoicePicker(ui,options,true,(id,name)->{
            if(!id.equals(ui.db.voiceId())){
                if(session==null || !session.changeVoice(id)){ui.notice("请稍后再试");return;}
                requestedId=id;requestedName=name;
            }
            closePicker();
        });
        overlay.addView(voicePanel,new FrameLayout.LayoutParams(MATCH,MATCH));
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        orb.active(false);ui.crown.bind(scroll);ui.configureCrown();ui.back=this::closePicker;
        if(ui.waveEnabled){
            voicePanel.setTranslationY(ui.px(28));voicePanel.setAlpha(0);
            voicePanel.animate().translationY(0).alpha(1).setDuration(190).start();
        }
    }
    private void closePicker(){
        if(voicePanel==null)return;
        picker.close();picker=null;voicePanel.animate().cancel();overlay.removeView(voicePanel);voicePanel=null;
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        orb.active(ui.waveEnabled && ui.hasWindowFocus());
        ui.crown.bind(caption);ui.configureCrown();ui.back=this::hang;
    }
    private void controls(){
        bar.removeAllViews();
        int gap=25;
        if(!ui.db.hasKey("live")){
            title.setText("实时通话");caption.notice(ui.getString(R.string.moss_setup));
            bar.addView(ui.button("配置","gear",ACCENT,SELECTED,()->{
                if(closing)return;
                stop();ui.services.form("live",ui::home,ui::home);
            }),ui.box(146,74));
        }else if(session!=null && session.closed()){
            bar.addView(ui.button("重试",null,ACCENT,SELECTED,this::start),ui.box(125,74));
        }else{
            boolean muted=session!=null&&session.muted;
            gap=14;
            bar.addView(ui.iconButton("切换音色","logo",SOFT,PANEL,this::pickVoice),ui.box(66,66));
            ui.gap(bar,gap);
            bar.addView(ui.iconButton("通话音量","volume",SOFT,PANEL,this::toggleVolume),ui.box(66,66));
            ui.gap(bar,gap);
            bar.addView(ui.iconButton(muted?"取消静音":"静音",muted?"mute":"voice",
                    muted?DARK:ACCENT,muted?ACCENT:PANEL,()->{
                        closeVolume();
                        if(session!=null){session.toggle();controls();}
                    }),ui.box(68,68));
        }
        ui.gap(bar,gap);
        bar.addView(ui.iconButton("挂断","end",0xffffffff,0xffb73641,this::hang),ui.box(72,72));
        // Cache the small buttons as they swing in. A change to the touch
        // position still redraws the affected glass surface.
        for(int i=0;i<bar.getChildCount();i++){
            View button=bar.getChildAt(i);
            if(button.isClickable()){
                button.setLayerType(View.LAYER_TYPE_SOFTWARE,null);
                button.setEnabled(i==bar.getChildCount()-1 || session!=null || progress==1);
            }
        }
    }
    private void start(){
        if(overlay==null || closing)return;
        if(!ui.db.hasKey("live"))return;
        if(orb!=null)orb.connecting(true);
        title.setText("正在连接");caption.notice(ui.getString(R.string.moss_title));
        FrameLayout owner=overlay;
        // Keep the visible call awake from dialing through playback, even with effects disabled.
        owner.setKeepScreenOn(true);
        ui.voice.microphone(()->{if(overlay==owner&&!closing)connect();},()->{
            if(overlay!=owner||closing)return;
            owner.setKeepScreenOn(false);
            title.setText("需要麦克风");caption.notice("允许录音后可重新拨打");
        });
    }
    private void connect(){
        String role=ui.profiles.selected(Profiles.LIVE);
        class Events implements MossLive.Listener{
            final MossLive client=new MossLive(this,ui.profiles.prompt(role),ui.db.voiceId(),ui.db.enabled("live.media",true));
            public void voiceChanged(String id,boolean accepted){
                ui.main.post(()->{
                    if(session!=client || client.closed())return;
                    if(id.equals(requestedId)){
                        if(accepted){ui.db.voice(id,requestedName);ui.notice(requestedName+" · 下一轮生效");}
                        else ui.notice("未能切换，保留当前音色");
                        requestedId=requestedName=null;
                    }else if(!accepted){
                        ui.db.voice("","服务默认");ui.notice("音色不可用，已恢复默认");
                    }
                });
            }
            public void state(String state,String text){
                ui.main.post(()->{
                    if(session!=client || client.closed())return;
                    if(client.ready && progress==1 && !closing)orb.connected();
                    if(client.ready && "正在连接".contentEquals(title.getText()))
                        orb.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    title.setText(client.visual()==MossLive.ANSWER && client.speakerControls()?"正在回答 · 轻触打断":state);
                    if(text!=null)caption.notice(text);
                });
            }
            public void caption(boolean assistant,String id,String text,boolean revision){
                ui.main.post(()->{
                    if(session==client && !client.closed() && caption!=null)
                        caption.snapshot(assistant,id,text,revision);
                });
            }
            public void inputTurn(String id){
                ui.main.post(()->{
                    if(session==client && !client.closed() && caption!=null)
                        caption.inputTurn(id);
                });
            }
            public void routeChanged(){
                ui.main.post(()->{
                    if(session==client && !client.closed())ui.setVolumeControlStream(client.stream());
                });
            }
            public void ended(String why){
                ui.main.post(()->{
                    if(session!=client)return;
                    if(orb!=null)orb.connecting(true);
                    closeVolume();closePicker();releaseAudio();title.setText("通话结束");caption.notice(why);controls();
                });
            }
        }
        MossLive client=new Events().client;
        boolean retrying=session!=null;
        requestedId=requestedName=null;
        oldVolumeStream=ui.getVolumeControlStream();
        ui.setVolumeControlStream(client.stream());
        int previous=ui.db.prefs.getInt("live.gain",LiveGain.DEFAULT);
        client.gain=LiveGain.limit(ui.db.prefs.getInt("live.speakerGain",LiveGain.upgraded(previous)),true);
        client.otherGain=ui.db.prefs.getInt("live.otherGain",-1);
        session=client;orb.audio=client;orb.invalidate();
        if(retrying)controls();
        ui.main.postDelayed(timeout,22000);
        route=new Route(client);ui.background(route::start);
    }
    private void releaseAudio(){
        ui.main.removeCallbacks(timeout);
        if(overlay!=null)overlay.setKeepScreenOn(false);
        if(route!=null){
            ui.setVolumeControlStream(oldVolumeStream);
            ui.background(route::release);route=null;
        }
    }
    private void end(){
        closeVolume();
        if(session!=null){session.close();session=null;}
        if(orb!=null)orb.audio=null;
        releaseAudio();
    }
    private void hang(){
        if(closing || overlay==null)return;
        closing=true;
        for(int i=0;i<bar.getChildCount();i++)bar.getChildAt(i).setEnabled(false);
        orb.freezeExpansion();
        end();morph(0,this::stop);
    }
    void stop(){
        if(overlay==null)return;
        closePicker();end();closing=false;
        if(transition!=null){transition.removeAllListeners();transition.cancel();transition=null;}
        ui.root.removeView(overlay);ui.layout.setVisibility(View.VISIBLE);ui.layout.setForeground(null);ui.root.light=1;ui.root.invalidate();
        ui.layout.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        source.setVisibility(View.VISIBLE);source.sync();
        ui.back=originalBack;ui.effectsChanged=null;
        ui.crown.bind(ui.scroll);ui.configureCrown();
        overlay=null;orb=null;caption=null;title=null;bar=null;source=null;
    }
}

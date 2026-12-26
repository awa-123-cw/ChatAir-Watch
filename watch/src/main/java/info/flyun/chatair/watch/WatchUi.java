package info.flyun.chatair.watch;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.provider.Settings;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.view.animation.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.widget.LinearLayout.LayoutParams;

/** Scale to the short side in pixels. Watch ROMs vary widely in their advertised logical density. */
abstract class WatchUi extends Activity {
    // One cyan hue, with contrast supplied by luminance. Coral denotes attention or destructive actions.
    static int INK=ThemePalette.active.ink, MUTED=ThemePalette.active.muted,
            ACCENT=ThemePalette.active.accent, SOFT=ThemePalette.active.soft,
            PANEL=ThemePalette.active.panel, PANEL2=ThemePalette.active.panel2,
            DARK=ThemePalette.active.dark, SELECTED=ThemePalette.active.selected,
            OUTLINE=ThemePalette.active.outline, TRACK=ThemePalette.active.track, ROSE=ThemePalette.active.rose;
    static final int MATCH=-1, WRAP=-2;
    final Handler main=new Handler(Looper.getMainLooper());
    WatchStore db;
    CrownController crown;
    ScrollView scroll;
    LinearLayout layout, content;
    PageMotion.Screen root;
    PageMotion motion;
    GlassField light;
    HomeArt illustration;
    GlassTouch contact;
    boolean reduced;
    private FrameLayout stage;
    private LinearLayout header;
    AirArt art;
    long waveTime;
    boolean waveEnabled;
    private boolean resumed;
    private final BroadcastReceiver powerChanges=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){ refreshEffects(); }
    };
    private final ContentObserver animationScale=new ContentObserver(main){
        @Override public void onChange(boolean self){ refreshEffects(); }
    };
    FormulaView formula;
    TextView probe;
    Runnable back,onLeave,effectsChanged;
    private float scale;
    private int signals;
    private Toast toast;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        db=new WatchStore(this);
        crown=new CrownController(this);
        if(Build.VERSION.SDK_INT>=28){
            WindowManager.LayoutParams flags=getWindow().getAttributes();
            flags.layoutInDisplayCutoutMode=Build.VERSION.SDK_INT>=30?
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS:
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(flags);
        }
        scale=Math.min(getResources().getDisplayMetrics().widthPixels/378f,
                getResources().getDisplayMetrics().density * 1.48f);
        applyTheme(ThemePalette.get(db.prefs.getInt("theme",ThemePalette.CURRENT)));
        stage=new FrameLayout(this);
        stage.setBackgroundColor(ThemePalette.active.background);
        motion=new PageMotion(this,stage);
        if(Build.VERSION.SDK_INT>=30){
            // System bars are transient. Only the soft keyboard should resize the editor.
            getWindow().setDecorFitsSystemWindows(false);
            stage.setOnApplyWindowInsetsListener((v,insets)->{
                boolean keyboard=insets.isVisible(WindowInsets.Type.ime());
                int ime=keyboard?insets.getInsets(WindowInsets.Type.ime()).bottom:0;
                // Some compact Android 11 IMEs fill the whole space below the status-bar
                // boundary, but report only the navigation strip as a bottom inset.
                if(keyboard && v.getHeight()>0 && v.getHeight()<=px(620)
                        && ime<=insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom){
                    int top=insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top;
                    if(top>=px(94) && top<v.getHeight()/2)ime=v.getHeight()-top;
                }
                if(v.getPaddingBottom()!=ime)v.setPadding(0,0,0,ime);
                return insets;
            });
        }
        setContentView(stage);
        stage.getViewTreeObserver().addOnGlobalFocusChangeListener((last,current)->{
            if(header!=null && header.isAttachedToWindow())adjustTop(header,layout.getHeight());
        });
        immersive();
    }

    final int px(float size){return Math.round(size*scale);}
    final void applyTheme(ThemePalette theme){
        ThemePalette.active=theme;
        INK=theme.ink;MUTED=theme.muted;ACCENT=theme.accent;SOFT=theme.soft;
        PANEL=theme.panel;PANEL2=theme.panel2;DARK=theme.dark;SELECTED=theme.selected;
        OUTLINE=theme.outline;TRACK=theme.track;ROSE=theme.rose;
        boolean glass=theme.id==ThemePalette.CURRENT || theme.id==ThemePalette.PORCELAIN;
        light=glass?new GlassField(getResources(),theme.id==ThemePalette.PORCELAIN):null;
        illustration=glass?null:new HomeArt(this,theme.id);
        if(stage!=null)stage.setBackgroundColor(theme.background);
        if(Build.VERSION.SDK_INT>=21){
            getWindow().setStatusBarColor(theme.background);
            getWindow().setNavigationBarColor(theme.background);
        }
    }
    final float sp(int size){return px(size)/getResources().getDisplayMetrics().scaledDensity;}
    final boolean eco(){return db.enabled("eco",false)||((PowerManager)getSystemService(POWER_SERVICE)).isPowerSaveMode();}
    final boolean animate(){
        // The settings observer can run before ValueAnimator receives the new scale from WindowManager.
        return !eco() && db.enabled("motion",true) &&
                Settings.Global.getFloat(getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,1)>0;
    }

    final void refreshEffects(){
        boolean previous=reduced;
        reduced=eco();
        waveEnabled=resumed && ((PowerManager)getSystemService(POWER_SERVICE)).isInteractive() && animate();
        if(previous!=reduced && root!=null)root.refreshGlass();
        if(contact!=null && (!waveEnabled || !hasWindowFocus()))contact.reset();
        if(art!=null)art.sync();
        if(effectsChanged!=null)effectsChanged.run();
        if(!waveEnabled)motion.finish();
        configureCrown();
    }

    private void immersive(){
        // On Android 11 the first tap after a rotary/key event can reveal navigation
        // and be swallowed if the insets controller loses its transient-bars behavior.
        if(Build.VERSION.SDK_INT>=31) {
            WindowInsetsController control=getWindow().getInsetsController();
            if(control!=null) {
                control.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                control.hide(WindowInsets.Type.systemBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    |View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)immersive();
        if(contact!=null && (!waveEnabled || !hasWindowFocus()))contact.reset();
        if(art!=null)art.sync();
        if(effectsChanged!=null)effectsChanged.run();
    }

    final LinearLayout row(){
        LinearLayout l=new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    final LinearLayout col(){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    final LayoutParams box(int w,int h){return new LayoutParams(w<0?w:px(w),h<0?h:px(h));}
    final LayoutParams weight(int h){return new LayoutParams(0,h<0?h:px(h),1);}
    final void gap(LinearLayout parent,int width){parent.addView(new Space(this),box(width,1));}
    final void space(int height){content.addView(new Space(this),box(1,height));}
    final TextView label(String text,int size,int color,boolean bold) {
        TextView v=new TextView(this);
        v.setTextColor(color);v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));
        v.setIncludeFontPadding(false);
        v.setGravity(Gravity.CENTER_VERTICAL);
        WatchType.style(v,bold);
        v.setText(text);
        v.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        return v;
    }

    final TextView para(String s,int size,int color) {
        TextView t=label(s,size,color,false);
        t.setLineSpacing(px(6),1.04f);
        t.setPadding(px(5),px(8),px(5),px(8));
        content.addView(t,box(MATCH,WRAP));
        return t;
    }
    final GradientDrawable bg(int color,int radius){
        GradientDrawable b=new GradientDrawable();
        b.setColor(color);b.setCornerRadius(px(radius));return b;
    }
    final void click(View v,String desc,int color,int radius,Runnable fn){
        v.setBackground(Glass.surface(this,color,radius));
        v.setContentDescription(desc);
        v.setFocusable(true);
        PageMotion.mark(v,desc);
        v.setOnClickListener(b->{
            motion.finish();
            motion.from(b.getTransitionName());
            fn.run();
        });
        v.setOnTouchListener(new GlassTouch(this,v));
    }
    final View icon(String name,int color){return new AirArt.Icon(this,name,color);}
    final View iconButton(String title,String glyph,int fg,int bg,Runnable action){
        LinearLayout b=row();b.setGravity(Gravity.CENTER);b.addView(icon(glyph,fg),box(29,29));
        click(b,title,bg,60,action);
        PageMotion.mark(b,"icon/"+title);
        return b;
    }
    final View button(String s,String glyph,int fg,int color,Runnable action){
        LinearLayout b=row();b.setGravity(Gravity.CENTER);
        if(glyph!=null){b.addView(icon(glyph,fg),box(26,26));gap(b,10);}
        TextView t=label(s,24,fg,true);
        t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);b.addView(t);
        click(b,s,color,ThemePalette.active.id==ThemePalette.EMBER?12:23,action);return b;
    }
    final void full(String s,String glyph,int fg,int color,Runnable action) {
        content.addView(button(s,glyph,fg,color,action),box(MATCH,76));space(16);
    }
    final void pair(View left,View right,int height){
        LinearLayout line=row();line.addView(left,weight(height));gap(line,16);line.addView(right,weight(height));
        content.addView(line,box(MATCH,height));space(16);
    }
    final void item(String title,String value,int color,Runnable fn){
        LinearLayout b=row();b.setPadding(px(21),0,px(15),0);
        TextView name=label(title,25,INK,ThemePalette.active.id==ThemePalette.ULTRAVIOLET);
        name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);
        b.addView(name,weight(MATCH));
        if(value!=null){
            TextView state=label(value,21,color,true);state.setMaxWidth(px(128));
            state.setSingleLine(true);state.setEllipsize(TextUtils.TruncateAt.END);
            b.addView(state);gap(b,3);
        }
        b.addView(icon("next",MUTED),box(18,18));
        click(b,title+(value==null?"":" "+value),PANEL,21,fn);
        PageMotion.mark(b,title);
        content.addView(b,box(MATCH,74));space(9);
    }
    final EditText field(String hint,String value,boolean multi,boolean secret){
        EditText e=input(hint,value,multi,secret);
        content.addView(e,box(MATCH,WRAP));space(16);
        return e;
    }
    final EditText input(String hint,String value,boolean multi,boolean secret){
        EditText e=new EditText(this);e.setTextColor(INK);e.setHintTextColor(MUTED);
        e.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(multi?26:23));
        e.setPadding(px(19),px(16),px(19),px(16));e.setHint(hint);
        e.setSingleLine(!multi);
        int flags=InputType.TYPE_CLASS_TEXT;
        if(multi) flags|=InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        else flags|=InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        if(secret) flags|=InputType.TYPE_TEXT_VARIATION_PASSWORD;
        e.setInputType(flags);
        if(!secret)WatchType.style(e,false);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(multi?4096:1024)});
        e.setMinHeight(px(multi?142:75));
        if(multi){e.setMaxLines(8);e.setGravity(Gravity.TOP|Gravity.START);}
        e.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI|EditorInfo.IME_FLAG_NO_FULLSCREEN
                |(Build.VERSION.SDK_INT>=26?EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING:0)
                |(multi?EditorInfo.IME_ACTION_NONE:EditorInfo.IME_ACTION_DONE));
        e.setSaveEnabled(false);
        if (Build.VERSION.SDK_INT>=26) e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setText(value);
        e.setSelection(e.length());
        GradientDrawable idle=bg(PANEL2,26);idle.setStroke(Math.max(1,px(1)),0x70000000|(OUTLINE&0xffffff));
        e.setBackground(idle);
        e.setOnFocusChangeListener((v,f)->{
            if(!f){e.setBackground(idle);return;}
            GradientDrawable shape=bg(PANEL2,26);shape.setStroke(px(2),ACCENT);v.setBackground(shape);
        });
        if(multi)e.setOnTouchListener(new View.OnTouchListener(){
            private float lastY;
            @Override public boolean onTouch(View v,MotionEvent ev){
                int action=ev.getActionMasked();
                float y=ev.getY();
                boolean inside=action==MotionEvent.ACTION_DOWN?
                        v.canScrollVertically(1)||v.canScrollVertically(-1):
                        action==MotionEvent.ACTION_MOVE && v.canScrollVertically(y<lastY?1:-1);
                v.getParent().requestDisallowInterceptTouchEvent(inside);
                lastY=y;
                return false;
            }
        });
        return e;
    }
    final void keyboard(EditText e) {
        e.requestFocus();
        PageMotion.Screen owner=root;
        motion.afterTitle(()->e.post(()->{
            if(owner==root && e.isAttachedToWindow() && e.hasFocus() && hasWindowFocus())
                ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
                        .showSoftInput(e,InputMethodManager.SHOW_IMPLICIT);
        }));
    }
    final void hideKeyboard(){
        View v=getCurrentFocus();
        if(v instanceof EditText) {
            ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(),0);
            v.clearFocus();
        }
    }

    /** Return the new title bar so a page can add an action without shrinking its scroll area. */
    final LinearLayout page(String title,Runnable up){
        return page(title==null?PageTrail.HOME:title,title,null,INK,up);
    }
    final LinearLayout page(String route,String title,String glyph,int accent,Runnable up){
        if(onLeave!=null){
            Runnable leave=onLeave;onLeave=null;
            leave.run();
        }
        effectsChanged=null;
        hideKeyboard();
        immersive();
        crown.stop();
        if(art!=null){art.stop();art=null;}
        root=motion.open(route,(getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        probe=null;signals=0;back=up;
        PageMotion.Screen screen=root;
        layout=title!=null && light!=null?new FrostedLayout(this,screen):col();
        layout.setFocusableInTouchMode(true);
        if(Build.VERSION.SDK_INT>=26)layout.setDefaultFocusHighlightEnabled(false);
        root.controls=layout;
        root.addView(layout,new FrameLayout.LayoutParams(MATCH,MATCH));layout.requestFocus();
        LinearLayout top=row();
        header=title==null?null:top;
        root.header=header;
        if(title!=null){
            top.setPadding(px(3),px(7),px(19),px(1));
            top.addView(iconButton("返回","back",ACCENT,PANEL, this::onBackPressed),box(55,55));gap(top,15);
            if(glyph!=null){
                root.icon=icon(glyph,accent);top.addView(root.icon,box(26,26));gap(top,11);
            }
            TextView text=label(title,31,INK,true);text.setSingleLine();text.setEllipsize(TextUtils.TruncateAt.END);
            root.title=text;
            top.addView(text,weight(MATCH));layout.addView(top,box(MATCH,82));
            layout.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
                if(view==layout)adjustTop(top,b-t);
            });
        }
        scroll=new ScrollView(this){
            @Override protected void onScrollChanged(int x,int y,int ox,int oy){
                super.onScrollChanged(x,y,ox,oy);
                screen.refreshVisibleGlass();
                if(screen.controls instanceof FrostedLayout)screen.controls.invalidate();
            }
        };
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(title!=null);
        scroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
        scroll.setScrollBarSize(Math.max(3,px(4)));
        if(Build.VERSION.SDK_INT>=29)scroll.setVerticalScrollbarThumbDrawable(bg(0x70000000|(ACCENT&0xffffff),4));
        scroll.setFillViewport(true);
        root.body=scroll;
        content=col();content.setPadding(px(20),px(title==null?6:10),px(20),px(19));
        scroll.addView(content,new ScrollView.LayoutParams(MATCH,WRAP));
        layout.addView(scroll,new LayoutParams(MATCH,0,1));
        crown.bind(scroll);
        configureCrown();
        return top;
    }
    final void fitChatTitle(String title){
        if(title.codePointCount(0,title.length())>5)
            root.title.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(22));
    }
    private void adjustTop(LinearLayout top,int h){
        boolean editing=getCurrentFocus() instanceof EditText;
        int target;
        if(root.footer!=null && h>0 && h<px(240))target=0;
        else if(h>0 && h<px(120))target=Math.min(px(45),h/2);
        else if((editing && root.footer==null) || (h>0 && h<px(270)))target=px(56);
        else target=px(82);
        if(top.getLayoutParams().height==target)return;
        top.getLayoutParams().height=target;
        for(int i=0;i<top.getChildCount();i++){
            View child=top.getChildAt(i);
            if(child.getLayoutParams().width>=px(45))
                child.getLayoutParams().height=Math.max(1,Math.min(child.getLayoutParams().width,target-px(9)));
        }
        top.post(top::requestLayout);
    }

    final void configureCrown(){
        crown.configure(db.enabled("reverse",false),db.prefs.getInt("speed",1),animate());
    }
    final void notice(String msg){
        if(toast!=null)toast.cancel();
        toast=Toast.makeText(this,msg,Toast.LENGTH_SHORT);toast.show();
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_SCROLL && motion!=null)motion.finish();
        if(crown!=null && crown.motion(e)){
            if(probe!=null) {
                boolean axis=Build.VERSION.SDK_INT>=26 && e.getAxisValue(MotionEvent.AXIS_SCROLL)!=0;
                probe.setText(getString(axis?R.string.rotary_probe:R.string.wheel_probe,++signals));
            }
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent key){
        if(key.getAction()==KeyEvent.ACTION_DOWN && motion!=null)motion.finish();
        if(crown!=null && crown.key(key)){
            if(probe!=null&&key.getAction()==KeyEvent.ACTION_DOWN)
                probe.setText(getString(R.string.button_probe,key.getKeyCode(),++signals));
            return true;
        }
        return super.dispatchKeyEvent(key);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN && crown!=null){motion.finish();crown.stop();}
        return super.dispatchTouchEvent(e);
    }
    // MainActivity registers OnBackInvokedDispatcher on API 33+. Keep legacy dispatch for older ROMs.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed(){
        motion.finish();motion.from(null);
        if(back!=null)back.run();else finish();
    }
    @Override protected void onPause(){
        resumed=false;
        unregisterReceiver(powerChanges);
        getContentResolver().unregisterContentObserver(animationScale);
        motion.finish();crown.stop();
        waveEnabled=false;
        if(contact!=null && (!waveEnabled || !hasWindowFocus()))contact.reset();
        if(art!=null)art.sync();
        if(effectsChanged!=null)effectsChanged.run();
        super.onPause();
    }
    @Override protected void onResume(){
        super.onResume();
        resumed=true;
        IntentFilter filter=new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(powerChanges,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(powerChanges,filter);
        getContentResolver().registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),false,animationScale);
        refreshEffects();
    }
    @Override protected void onDestroy(){
        motion.finish();crown.stop();main.removeCallbacksAndMessages(null);
        if(formula!=null)formula.release();
        super.onDestroy();
    }
}

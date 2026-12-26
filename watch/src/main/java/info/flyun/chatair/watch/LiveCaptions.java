package info.flyun.chatair.watch;

import android.graphics.text.LineBreaker;
import android.animation.ValueAnimator;
import android.view.animation.DecelerateInterpolator;
import android.view.*;
import android.widget.*;
import java.util.LinkedHashMap;
import static info.flyun.chatair.watch.WatchUi.*;

/** In-memory snapshots. A turn is replaced in place, including late corrections. */
final class LiveCaptions extends ScrollView implements CrownController.ScrollTarget {
    private final MainActivity ui;
    private final LinearLayout lines;
    private final LinkedHashMap<String,TextView> turns=new LinkedHashMap<>();
    private ReplyInk ink;
    private boolean follow=true,tracking,placing;
    private View anchor;
    private int anchorOffset;
    private ValueAnimator glide;
    private int destination;
    private int sequence;
    private String previous="",currentInput="";
    private void followTail(){
        if(!follow || tracking || !isAttachedToWindow())return;
        int last=Math.max(0,getChildAt(0).getHeight()-getHeight());
        if(glide!=null && glide.isRunning() && destination==last)return;
        cancelGlide();
        int distance=last-getScrollY();
        if(distance==0)return;
        if(!ui.waveEnabled || distance<0 || distance>getHeight()){place(last);return;}
        destination=last;
        glide=ValueAnimator.ofInt(getScrollY(),last);
        glide.setDuration(152);
        glide.setInterpolator(new DecelerateInterpolator());
        glide.addUpdateListener(a->place((int)a.getAnimatedValue()));
        glide.start();
    }
    private void place(int y){placing=true;scrollTo(0,y);placing=false;}
    private void cancelGlide(){if(glide!=null){glide.cancel();glide=null;}}
    private void settleInk(){if(ink!=null){ink.finish();ink=null;}}
    @Override public void onCrownStart(){
        cancelGlide();settleInk();anchor=null;follow=false;
    }
    @Override protected void onDetachedFromWindow(){cancelGlide();settleInk();super.onDetachedFromWindow();}
    LiveCaptions(MainActivity ui){
        super(ui);this.ui=ui;
        // Keep native text display lists. An animated row should not upload a
        // new software bitmap of the entire scrolling caption strip every frame.
        setVerticalScrollBarEnabled(true);
        setVerticalFadingEdgeEnabled(true);setFadingEdgeLength(ui.px(6));
        setScrollBarSize(Math.max(2,ui.px(3)));
        if(android.os.Build.VERSION.SDK_INT>=29)setVerticalScrollbarThumbDrawable(
                ui.bg(0xbb000000|(ThemePalette.active.accent&0x00ffffff),3));
        setOverScrollMode(OVER_SCROLL_NEVER);
        setFillViewport(true);
        lines=ui.col();lines.setGravity(Gravity.CENTER);
        lines.setPadding(ui.px(7),0,ui.px(7),0);
        addView(lines,new LayoutParams(MATCH,WRAP));
        setOnScrollChangeListener((v,x,y,ox,oy)->{
            if(placing)return;
            cancelGlide();anchor=null;
            if(y<oy){follow=false;settleInk();}
            if(!canScrollVertically(1))follow=true;
        });
    }
    private TextView line(String text,int color){
        TextView t=ui.label(text,ui.db.enabled("larger",false)?24:21,color,false);
        // The last line can cross the brass rim or an antenna on compact displays.
        if(ui.illustration!=null)t.setShadowLayer(ui.px(2),0,ui.px(1),0xf5000000);
        t.setSingleLine(false);t.setHorizontallyScrolling(false);
        if(android.os.Build.VERSION.SDK_INT>=29)t.setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(ui.px(2),1f);
        lines.addView(t,ui.box(MATCH,WRAP));
        return t;
    }
    void notice(String text){
        cancelGlide();settleInk();anchor=null;
        turns.clear();lines.removeAllViews();previous="";currentInput="";
        follow=true;line(text,SOFT);requestLayout();
    }
    /** The current input turn may be the first event shown as a server revision. */
    void inputTurn(String id){
        if(id!=null && !id.isEmpty())currentInput="u/"+id;
    }
    void snapshot(boolean assistant,String id,String text,boolean revision){
        if(text==null||text.trim().isEmpty()){
            if(assistant && revision && !id.isEmpty()){
                TextView row=turns.remove("a/"+id);
                if(ink!=null && ink.view==row)settleInk();
                if(row!=null){lines.removeView(row);if(row==anchor)anchor=null;}
            }
            return;
        }
        String role=assistant?"a/":"u/";
        String key=id.isEmpty()?(!assistant && !currentInput.isEmpty()?currentInput:
                previous.startsWith(role)?previous:role+"local-"+(++sequence)):role+id;
        TextView row=turns.get(key);
        if(!follow && !tracking && anchor==null){
            for(int i=0;i<lines.getChildCount();i++){
                View item=lines.getChildAt(i);
                if(item.getBottom()>getScrollY()){
                    anchor=item;anchorOffset=getScrollY()-item.getTop();break;
                }
            }
        }
        if(row==null){
            // Assistant revisions only correct an interruption that was already shown.
            // A current input revision may be its first event and must not disappear;
            // a revision for an old expired input turn is ignored instead of reviving it.
            if(revision && (assistant || !key.equals(currentInput)))return;
            settleInk();
            if(turns.isEmpty())lines.removeAllViews();
            if(turns.size()>=12){
                String first=turns.keySet().iterator().next();
                TextView expired=turns.remove(first);
                lines.removeView(expired);
                if(expired==anchor){anchor=null;place(0);}
            }
            previous=key;
            row=line("",assistant?INK:SOFT);
            row.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            row.setPadding(0,ui.px(2),0,ui.px(2));
            turns.put(key,row);
        }
        String prefix=assistant?"助手  ":"我  ",value=prefix+text;
        if(revision && ink!=null && ink.view==row)settleInk();
        if(value.contentEquals(row.getText()))return;
        // An interruption, correction or old turn is immediately authoritative.
        if(assistant && !revision && key.equals(previous) && follow && ui.waveEnabled
                && value.startsWith(row.getText().toString())){
            int from=Math.max(prefix.length(),row.length());
            if(ink==null)ink=new ReplyInk(ui,row);
            row.setText(value,TextView.BufferType.SPANNABLE);
            ink.append(from);
        }else{
            if(ink!=null && ink.view==row)settleInk();
            row.setText(value);
        }
    }
    @Override protected void onLayout(boolean change,int l,int t,int r,int b){
        placing=true;super.onLayout(change,l,t,r,b);placing=false;
        if(!follow && !tracking && anchor!=null && anchor.getParent()==lines)
            place(anchor.getTop()+anchorOffset);
        anchor=null;
        if(!tracking && !canScrollVertically(1))follow=true;
        followTail();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){tracking=true;cancelGlide();anchor=null;}
        boolean used=super.dispatchTouchEvent(event);
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
            // Content may have grown during a stationary touch. Only an actual scroll
            // above (including a crown event) should cancel following the conversation.
            tracking=false;
            if(!canScrollVertically(1))follow=true;
            if(follow)followTail();
        }
        return used || action==MotionEvent.ACTION_DOWN;
    }
}

package info.flyun.chatair.watch;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.text.TextUtils;
import android.view.animation.PathInterpolator;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import static info.flyun.chatair.watch.WatchUi.*;

/** Optional, bounded text from the provider. Never mounted in a saved transcript or a formula view. */
final class ThoughtCard extends LinearLayout {
    private final WatchUi ui;
    private final TextView heading, detail;
    private final View arrow;
    private final WatchStore.Turn turn;
    private boolean streaming;
    private ValueAnimator resize;
    private String text="";

    ThoughtCard(WatchUi ui,WatchStore.Turn turn){
        super(ui);
        this.ui=ui;
        this.turn=turn;
        setOrientation(VERTICAL);
        setPadding(ui.px(18),ui.px(10),ui.px(18),ui.px(14));
        LinearLayout top=ui.row();
        heading=ui.label("",21,ACCENT,true);
        top.addView(heading,ui.weight(MATCH));
        arrow=ui.icon("next",SOFT);
        arrow.setRotation(turn.thoughtExpanded?-90:90);
        top.addView(arrow,ui.box(26,26));
        addView(top,ui.box(MATCH,40));
        detail=ui.label("",21,MUTED,false);
        detail.setLineSpacing(ui.px(5),1.03f);
        detail.setGravity(Gravity.TOP);
        addView(detail,ui.box(MATCH,WRAP));
        ui.click(this,"展开思考内容",PANEL2,24,()->{
            if(resize!=null)resize.cancel();
            int previous=detail.getHeight();
            turn.thoughtExpanded=!turn.thoughtExpanded;
            render();
            arrow.animate().cancel();
            int angle=turn.thoughtExpanded?-90:90;
            if(ui.animate() && previous>0){
                arrow.animate().rotation(angle).setDuration(215).start();
                reveal(previous);
            }else arrow.setRotation(angle);
        });
        setVisibility(GONE);
        LayoutParams lp=ui.box(MATCH,WRAP);
        lp.bottomMargin=ui.px(12);
        ui.content.addView(this,lp);
    }

    private void reveal(int previous) {
        detail.measure(MeasureSpec.makeMeasureSpec(detail.getWidth(),MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
        int next=detail.getMeasuredHeight();
        if(previous==next)return;
        // Bound travel even if a remote service returns several screens of text.
        int clip=Math.min(Math.abs(next-previous),ui.px(246));
        resize=ValueAnimator.ofInt(previous,previous+Integer.signum(next-previous)*clip);
        resize.setDuration(220);
        resize.setInterpolator(new PathInterpolator(.2f,0,.18f,1));
        resize.addUpdateListener(a->{
            detail.getLayoutParams().height=(int)a.getAnimatedValue();
            detail.requestLayout();
        });
        resize.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator a){
                resize=null;
                detail.getLayoutParams().height=WRAP;
                detail.requestLayout();
            }
        });
        resize.start();
    }

    @Override protected void onDetachedFromWindow(){
        if(resize!=null)resize.cancel();
        super.onDetachedFromWindow();
    }

    void update(String value, boolean streaming) {
        if(value.isEmpty() || (value.equals(text) && this.streaming==streaming))return;
        this.streaming=streaming;
        text=value;
        if(getVisibility()!=VISIBLE){
            setVisibility(VISIBLE);
            if(streaming && ui.animate()){
                setAlpha(0);
                setTranslationY(ui.px(-7));
                animate().alpha(1).translationY(0).setDuration(190).start();
            }
        }
        render();
    }

    private void render(){
        boolean expanded=turn.thoughtExpanded;
        heading.setText(streaming?"正在思考…":"思考内容");
        setContentDescription(expanded?"收起思考内容":"展开思考内容");
        detail.setMaxLines(expanded?Integer.MAX_VALUE:2);
        detail.setEllipsize(expanded?null:TextUtils.TruncateAt.END);
        String view=text;
        if(!expanded && streaming && text.length()>23){
            int start=text.length()-23;
            if(Character.isLowSurrogate(text.charAt(start)))start++;
            view="…"+text.substring(start).replace('\n',' ');
        }
        detail.setText(MainActivity.readable(view));
    }
}

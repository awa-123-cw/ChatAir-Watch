package info.flyun.chatair.watch;

import android.animation.ValueAnimator;
import android.view.*;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

/** The lens and glyph share one bounded spring, independent of the current background drawable. */
final class GlassTouch implements View.OnTouchListener,View.OnAttachStateChangeListener {
    private final WatchUi ui;
    private final View view;
    private final AirArt.Icon glyph;
    private final ButtonPose pose=new ButtonPose();
    private ValueAnimator spring;
    private float value,x=.5f,y=.5f;
    private int pointer=-1;
    private Glass material;
    private boolean quick;

    GlassTouch(WatchUi ui,View view){
        this.ui=ui;this.view=view;
        View first=view instanceof ViewGroup?((ViewGroup)view).getChildAt(0):null;
        glyph=first instanceof AirArt.Icon?(AirArt.Icon)first:null;
        view.addOnAttachStateChangeListener(this);
    }
    @Override public void onViewAttachedToWindow(View v){}
    @Override public void onViewDetachedFromWindow(View v){reset();}
    @Override public boolean onTouch(View v,MotionEvent event){
        int action=event.getActionMasked();
        boolean down=action==MotionEvent.ACTION_DOWN;
        if(down){
            if(ui.contact!=null)ui.contact.reset();
            ui.contact=this;
            quick=false;pointer=event.getPointerId(0);
            if(view.getBackground() instanceof Glass){
                material=(Glass)view.getBackground();
                if(ui.waveEnabled && material.hasLens())material.findNeighbour(view);
            }
        }
        if(pointer<0)return false;
        int index=event.findPointerIndex(pointer);
        if(down || (action==MotionEvent.ACTION_MOVE && index>=0)){
            x=Math.max(0,Math.min(1,event.getX(index)/Math.max(1,v.getWidth())));
            y=Math.max(0,Math.min(1,event.getY(index)/Math.max(1,v.getHeight())));
            if(down)animate(true);else apply(value);
        }else if(action==MotionEvent.ACTION_CANCEL || index<0 || action==MotionEvent.ACTION_UP ||
                (action==MotionEvent.ACTION_POINTER_UP && index==event.getActionIndex())){
            quick=value==0;pointer=-1;
            if(ui.contact==this)ui.contact=null;
            animate(false);
        }
        return false;
    }
    void reset(){
        if(ui.contact==this)ui.contact=null;
        if(spring!=null){spring.cancel();spring=null;}
        pointer=-1;apply(0);material=null;
    }
    private void animate(boolean down){
        if(spring!=null)spring.cancel();
        if(!ui.waveEnabled){apply(down?1:0);return;}
        if(!down)value=Math.max(.24f,value);
        spring=ValueAnimator.ofFloat(value,down?1:0);
        spring.setDuration(down?122:336);
        spring.setInterpolator(down?new PathInterpolator(.18f,.68f,.28f,1):new OvershootInterpolator(1.36f));
        spring.addUpdateListener(a->{
            if(!ui.waveEnabled || !view.isAttachedToWindow())reset();
            else apply((float)a.getAnimatedValue());
        });
        spring.start();
    }
    private void apply(float amount){
        value=amount;
        float force=ui.waveEnabled && !quick?amount:0;
        float dx=(x-.5f)*2,dy=(y-.5f)*2;
        boolean compact=view.getWidth()<ui.px(110);
        // Measure the resting rectangle against every clipping ancestor. Measuring a stretched
        // view would feed the previous transform back into the next one.
        int l=0,t=0,r=0,b=0,ox=0,oy=0;
        if(force!=0){
            l=t=r=b=Integer.MAX_VALUE;
            for(View node=view;node.getParent() instanceof ViewGroup;){
                ViewGroup parent=(ViewGroup)node.getParent();
                ox+=node.getLeft()-parent.getScrollX();oy+=node.getTop()-parent.getScrollY();
                boolean pad=parent.getClipToPadding();
                if(parent.getClipChildren() || pad || parent instanceof PageMotion.Screen){
                    l=Math.min(l,ox-(pad?parent.getPaddingLeft():0));
                    t=Math.min(t,oy-(pad?parent.getPaddingTop():0));
                    r=Math.min(r,parent.getWidth()-ox-view.getWidth()-(pad?parent.getPaddingRight():0));
                    b=Math.min(b,parent.getHeight()-oy-view.getHeight()-(pad?parent.getPaddingBottom():0));
                }
                if(parent instanceof PageMotion.Screen)break;
                node=parent;
            }
        }
        pose.fit(view.getWidth(),l,r,1+force*(compact?.054f:.023f),dx*force*ui.px(6));
        view.setScaleX(pose.scale);view.setTranslationX(pose.shift);
        pose.fit(view.getHeight(),t,b,1-force*(compact?.042f:.052f),dy*force*ui.px(4));
        view.setScaleY(pose.scale);view.setTranslationY(pose.shift);
        if(glyph!=null){
            float swing="gear".equals(glyph.name)?27:"send".equals(glyph.name)?-16:compact?-9:7;
            glyph.setRotation(swing*force);glyph.setTranslationX(dx*force*ui.px(3));
            glyph.setTranslationY((dy-.72f)*force*ui.px(2));
        }
        if(material!=null){
            material.contact(view,x,y,Math.max(0,amount),pointer<0 && amount==0);
            if(pointer<0 && amount==0)material=null;
        }
    }
}

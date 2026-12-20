package info.flyun.chatair.watch;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import java.io.IOException;
import static info.flyun.chatair.watch.WatchUi.MATCH;

/** Fit image in the viewport, with focal-point pinch and one visible high resolution region. */
final class ArtViewer extends View implements CrownController.Selection {
    private final MainActivity ui;
    private final Bitmap preview;
    private final int width,height;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF from=new RectF(),target=new RectF(),shown=new RectF();
    private final Rect tileArea=new Rect();
    private final GestureDetector taps;
    private final int slop;
    private final Runnable decode=this::requestDetail;
    private Bitmap tile;
    private Runnable previousBack;
    private float fit=1,zoom=1,tx,ty,originX,originY,lastX,lastY,spanX,spanY,span,openness;
    private int generation,pointer=-1;
    private boolean busy,dragging,multiple,closing;
    private ValueAnimator motion;

    ArtViewer(MainActivity ui,Bitmap preview,int width,int height){
        super(ui);this.ui=ui;this.preview=preview;this.width=width;this.height=height;
        setContentDescription("轻点返回");
        setClickable(true);
        taps=new GestureDetector(ui,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent event){return true;}
            @Override public boolean onSingleTapConfirmed(MotionEvent event){
                if(!multiple && isAttachedToWindow())performClick();
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e){
                toggle(e.getX(),e.getY());return true;
            }
        });
        taps.setIsLongpressEnabled(false);
        slop=Math.max(1,ViewConfiguration.get(ui).getScaledTouchSlop());
    }

    void open(View anchor){
        ui.motion.finish();
        int[] pos=new int[2],base=new int[2];
        anchor.getLocationInWindow(pos);ui.root.getLocationInWindow(base);
        from.set(pos[0]-base[0],pos[1]-base[1],pos[0]-base[0]+anchor.getWidth(),pos[1]-base[1]+anchor.getHeight());
        previousBack=ui.back;ui.back=this::dismiss;
        ui.crown.select(this);
        ui.layout.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        ui.root.addView(this,new FrameLayout.LayoutParams(MATCH,MATCH));
        transition(true);
    }
    private void transition(boolean enter){
        cancelMotion();
        if(!ui.waveEnabled){openness=enter?1:0;invalidate();if(!enter)close();return;}
        float start=openness;
        motion=ValueAnimator.ofFloat(0,1);
        motion.setInterpolator(new PathInterpolator(.2f,.01f,.18f,1));
        motion.setDuration(enter?340:255);
        motion.addUpdateListener(a->{
            float t=(float)a.getAnimatedValue();
            openness=enter?start+(1-start)*t:start*(1-t);
            invalidate();
            if(!enter && t>=1)close();
        });
        motion.start();
    }
    private void cancelMotion(){if(motion!=null){motion.cancel();motion=null;}}
    private void dismiss(){
        if(closing||!isAttachedToWindow())return;
        closing=true;
        transition(false);
    }
    @Override public boolean performClick(){
        super.performClick();
        dismiss();
        return true;
    }
    private void close(){
        if(getParent()!=ui.root)return;
        ui.back=previousBack;
        ui.layout.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        ui.crown.bind(ui.scroll);
        ui.root.removeView(this);
    }
    @Override protected void onDetachedFromWindow(){
        generation++;cancelMotion();removeCallbacks(decode);tile=null;
        super.onDetachedFromWindow();
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){
        fit=Math.min(w/(float)width,h/(float)height);
        if(ow>0&&oh>0){tx*=w/(float)ow;ty*=h/(float)oh;}
        constrain();
    }
    private static float limit(float shift,float excess){
        float max=Math.max(0,excess*.5f);
        return Math.max(-max,Math.min(max,shift));
    }
    private void constrain(){
        float w=width*fit*zoom,h=height*fit*zoom;
        tx=limit(tx,w-getWidth());ty=limit(ty,h-getHeight());
        float l=(getWidth()-w)*.5f+tx,t=(getHeight()-h)*.5f+ty;
        target.set(l,t,l+w,t+h);
        generation++;removeCallbacks(decode);invalidate();
    }
    private void focus(float next,float oldX,float oldY,float x,float y){
        if(Float.isInfinite(next)||Float.isNaN(next))return;
        next=Math.max(1,Math.min(next,12));
        float factor=next/zoom;
        tx=x-getWidth()*.5f-(oldX-getWidth()*.5f-tx)*factor;
        ty=y-getHeight()*.5f-(oldY-getHeight()*.5f-ty)*factor;
        zoom=next;constrain();
    }
    private void toggle(float x,float y){
        cancelMotion();
        float end=zoom>1.04f?1:3;
        if(!ui.waveEnabled){focus(end,x,y,x,y);settle();return;}
        motion=ValueAnimator.ofFloat(zoom,end);
        motion.setDuration(280);motion.setInterpolator(new PathInterpolator(.22f,0,.14f,1));
        motion.addUpdateListener(a->{focus((float)a.getAnimatedValue(),x,y,x,y);settle();});
        motion.start();
    }
    // Android's minimum scaling span can exceed half the watch face. Start at finger
    // placement and preserve the point under the midpoint, even as both fingers move.
    private void pinch(MotionEvent e,boolean begin){
        float x=(e.getX(0)+e.getX(1))*.5f,y=(e.getY(0)+e.getY(1))*.5f;
        float length=Math.max(2*slop,(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1)));
        if(!begin && span>0)focus(zoom*length/span,spanX,spanY,x,y);
        span=length;spanX=x;spanY=y;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(closing)return true;
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            cancelMotion();openness=1;invalidate();
            multiple=false;dragging=false;pointer=e.getPointerId(0);
            originX=lastX=e.getX();originY=lastY=e.getY();
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if(action==MotionEvent.ACTION_POINTER_DOWN){
            multiple=true;cancelMotion();removeCallbacks(decode);
            if(e.getPointerCount()==2)pinch(e,true);
        }
        taps.onTouchEvent(e);
        if(action==MotionEvent.ACTION_POINTER_UP){
            span=0;
            int remain=e.getActionIndex()==0?1:0;
            pointer=e.getPointerId(remain);
            lastX=e.getX(remain);lastY=e.getY(remain);dragging=true;
        }else if(action==MotionEvent.ACTION_MOVE && e.getPointerCount()==2){
            pinch(e,false);
        }else if(action==MotionEvent.ACTION_MOVE && e.getPointerCount()==1){
            int i=e.findPointerIndex(pointer);
            if(i>=0){
                float x=e.getX(i),y=e.getY(i);
                if(!dragging)dragging=Math.hypot(x-originX,y-originY)>slop;
                if(dragging){tx+=x-lastX;ty+=y-lastY;constrain();}
                lastX=x;lastY=y;
            }
        }else if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_UP){
            pointer=-1;span=0;settle();getParent().requestDisallowInterceptTouchEvent(false);
        }
        return true;
    }
    @Override public void step(int steps){
        if(steps==0||closing)return;
        cancelMotion();openness=1;
        float x=getWidth()*.5f,y=getHeight()*.5f;
        focus((float)(zoom*Math.pow(1.24,steps)),x,y,x,y);settle();
    }
    @Override public void confirm(){if(!closing){openness=1;toggle(getWidth()*.5f,getHeight()*.5f);}}
    @Override public void cancelTimer(){}
    private void settle(){
        removeCallbacks(decode);
        if(preview.getWidth()<width && target.width()>preview.getWidth()*1.02f)postDelayed(decode,108);
        else tile=null;
    }
    private void requestDetail(){
        if(closing||!isAttachedToWindow())return;
        if(busy){postDelayed(decode,94);return;}
        final float scale=fit*zoom;
        final Rect region=new Rect(Math.max(0,(int)(-target.left/scale)),Math.max(0,(int)(-target.top/scale)),
                Math.min(width,(int)Math.ceil((getWidth()-target.left)/scale)),
                Math.min(height,(int)Math.ceil((getHeight()-target.top)/scale)));
        if(region.isEmpty() || (tile!=null && tileArea.equals(region)))return;
        final int ticket=generation;
        busy=true;
        ServicePages.NETWORK.execute(()->{
            Bitmap detail=decodeTile(region);
            ui.main.post(()->{
                busy=false;
                if(generation!=ticket || closing || !isAttachedToWindow())return;
                if(detail!=null){tile=detail;tileArea.set(region);invalidate();}
            });
        });
    }
    private Bitmap decodeTile(Rect rect){
        BitmapRegionDecoder decoder=null;
        try{
            decoder=BitmapRegionDecoder.newInstance(Artwork.file(ui).getPath(),false);
            if(decoder==null || decoder.getWidth()!=width || decoder.getHeight()!=height)return null;
            BitmapFactory.Options opt=new BitmapFactory.Options();
            opt.inSampleSize=1;
            while(Math.max(rect.width(),rect.height())/opt.inSampleSize>1024)opt.inSampleSize*=2;
            return decoder.decodeRegion(rect,opt);
        }catch(IOException|RuntimeException unavailable){return null;}
        finally{if(decoder!=null)decoder.recycle();}
    }
    float magnification(){return zoom;}
    boolean detailed(){return tile!=null;}
    @Override protected void onDraw(Canvas c){
        c.drawColor(Color.argb(Math.round(255*openness),0,0,0));
        if(openness<1){
            float inv=1-openness;
            shown.set(from.left*inv+target.left*openness,from.top*inv+target.top*openness,
                    from.right*inv+target.right*openness,from.bottom*inv+target.bottom*openness);
        }else shown.set(target);
        c.drawBitmap(preview,null,shown,p);
        if(tile!=null && openness==1){
            float s=fit*zoom;
            shown.set(target.left+s*tileArea.left,target.top+s*tileArea.top,
                    target.left+s*tileArea.right,target.top+s*tileArea.bottom);
            c.drawBitmap(tile,null,shown,p);
        }
    }
}
